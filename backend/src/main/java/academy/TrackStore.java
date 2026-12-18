package academy;

import java.util.*;
import java.time.*;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;

/** Supplied helpers for the SD workflow. Learner rules stay in your own service code. */
@Repository
class TrackStore {
    private final JdbcTemplate db;
    TrackStore(JdbcTemplate db) { this.db = db; }

    Map<String,Object> row(String sql, Object... params) {
        var rows=db.queryForList(sql,params);
        if (rows.isEmpty()) throw new Problem(404,"NOT_FOUND");
        return rows.get(0);
    }

    void check(boolean valid) { if(!valid) throw new Problem(400,"INVALID_INPUT"); }
    void blocked(String sql, Object... params) {
        if (!db.queryForList(sql,params).isEmpty()) throw new Problem(409,"DEPENDENT_RECORD");
    }
    static String name(String value, String field) {
        String v = value == null ? "" : value.strip();
        if (v.length() < 2 || v.length() > 100) throw Problem.field(field, "2 to 100 characters");
        return v;
    }

    @Transactional(propagation=Propagation.MANDATORY)
    void audit(Actor actor, String entity, long id, String action, int delta) {
        db.update("insert into events(actor_id,entity_type,entity_id,action,quantity_delta) values(?,?,?,?,?)",
                actor.id(),entity,id,action,delta);
    }

    /** Locks one case row and refuses anything that is no longer OPEN. Call it first in a claim. */
    @Transactional(propagation=Propagation.MANDATORY)
    Map<String,Object> lockOpen(long id) {
        var record=row("select * from cases where id=? for update",id);
        if(!"OPEN".equals(record.get("status"))) throw new Problem(409,"ALREADY_DECIDED");
        return record;
    }

    static final Instant NOW=Instant.parse("2026-06-15T02:00:00Z");
    static Instant deadline(int responseMinutes) { return NOW.plusSeconds(responseMinutes*60L); }
    record Edit(String name,Integer responseMinutes) {}
    record Change(Boolean enabled) {}
    void allowRead(Actor actor,long id) {}
    void edit(long id,Edit e) {
        String name = name(e.name(), "name");
        Integer minutes = e.responseMinutes();
        if (minutes == null || minutes < 15 || minutes > 480 || minutes % 15 != 0)
            throw Problem.field("responseMinutes", "15 to 480 in steps of 15");
        db.update("update services set name=?,response_minutes=? where id=?",name,minutes,id);
    }
    void checkDeactivation(long id) {
        blocked("select id from cases where service_id=? and status<>'RESOLVED'",id);
    }
    void change(long id,Map<String,Object> old,Change e) {
        if (e.enabled()==null) throw Problem.field("enabled", "true or false");
        if (!e.enabled()) blocked("select id from cases where service_id=? and owner_id=? and status='ASSIGNED'",old.get("service_id"),old.get("agent_id"));
        db.update("update routes set enabled=? where id=?",e.enabled(),id);
    }
    List<Map<String,Object>> agentQueue(Actor actor) {
        actor.require("agent");
        return db.queryForList("select c.* from cases c join routes r on c.service_id=r.service_id where r.agent_id=? and (r.enabled=1 or c.owner_id=?)",actor.id(),actor.id());
    }

    /**
     * Locks the route row for one service and agent and returns it, or empty when there is none.
     * It decides nothing: read its enabled column yourself before claiming.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    Optional<Map<String,Object>> lockRoute(long serviceId, long agentId) {
        return db.queryForList("select * from routes where service_id=? and agent_id=? for update",serviceId,agentId)
                .stream().findFirst();
    }

    /**
     * Supplied assignment writer • Marks the case ASSIGNED to the actor, stamps claimedAt and records one event.
     * It checks nothing: pass the row returned by lockOpen, after your role and route checks,
     * inside the same transaction.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    void writeDecision(Map<String,Object> lockedCase, Actor actor) {
        long id=((Number)lockedCase.get("id")).longValue();
        db.update("update cases set status='ASSIGNED',owner_id=?,claimed_at=utc_timestamp(6) where id=?",actor.id(),id);
        Faults.check("decision");
        audit(actor,"cases",id,"ASSIGNED",0);
    }

    /** Supplied resolve action. Only the current owner resolves an ASSIGNED case. */
    void other(long id,Actor actor,String resolution) {
        String r = resolution == null ? "" : resolution.strip();
        if (r.length() < 10 || r.length() > 300) throw Problem.field("resolution", "10 to 300 characters");
        var entry=row("select owner_id,status from cases where id=? for update",id);
        if(!Integer.toString(actor.id()).equals(String.valueOf(entry.get("owner_id")))) throw new Problem(403,"FORBIDDEN");
        if(!"ASSIGNED".equals(entry.get("status"))) throw new Problem(409,"ALREADY_DECIDED");
        db.update("update cases set status='RESOLVED',resolved_at=utc_timestamp(6),resolution=? where id=?",r,id);
    }
}
