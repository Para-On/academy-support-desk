package academy;

import java.util.*;
import java.time.*;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;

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

    @Transactional(propagation=Propagation.MANDATORY)
    void audit(Actor actor, String entity, long id, String action, int delta) {
        db.update("insert into events(actor_id,entity_type,entity_id,action,quantity_delta) values(?,?,?,?,?)",
                actor.id(),entity,id,action,delta);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    Map<String,Object> lockOpen(long id) {
        var record=row("select * from cases where id=? for update",id);
        if(!"OPEN".equals(record.get("status"))) throw new Problem(409,"ALREADY_DECIDED");
        return record;
    }


    static final Instant NOW=Instant.parse("2026-06-15T02:00:00Z");
    static Instant deadline(int responseMinutes) { return NOW.plusSeconds(responseMinutes*60L); }
    record Edit(String name,int responseMinutes) {}
    record Change(Boolean enabled) {}
    void allowRead(Actor actor,long id) {}
    void edit(long id,Edit e) {
        check(e.name()!=null && e.name().strip().length()>=2 && e.responseMinutes()>=15 && e.responseMinutes()<=480 && e.responseMinutes()%15==0);
        db.update("update services set name=?,response_minutes=? where id=?",e.name().strip(),e.responseMinutes(),id);
    }
    void checkDeactivation(long id) {
        blocked("select id from cases where service_id=? and status<>'RESOLVED'",id);
    }
    void change(long id,Map<String,Object> old,Change e) {
        check(e.enabled()!=null);
        if (!e.enabled()) blocked("select id from cases where service_id=? and owner_id=? and status='ASSIGNED'",old.get("service_id"),old.get("agent_id"));
        db.update("update routes set enabled=? where id=?",e.enabled(),id);
    }
    List<Map<String,Object>> agentQueue(Actor actor) {
        actor.require("agent");
        return db.queryForList("select c.* from cases c join routes r on c.service_id=r.service_id where r.agent_id=? and (r.enabled=1 or c.owner_id=?)",actor.id(),actor.id());
    }
    @Transactional(propagation=Propagation.MANDATORY)
    void writeDecision(long id,Actor actor) {
        actor.require("agent");
        var entry=lockOpen(id);
        if(db.queryForList("select id from routes where service_id=? and agent_id=? and enabled=1 for update",entry.get("service_id"),actor.id()).isEmpty())
            throw new Problem(403,"FORBIDDEN");
        db.update("update cases set status='ASSIGNED',owner_id=?,claimed_at=utc_timestamp(6) where id=?",actor.id(),id);
        audit(actor,"cases",id,"ASSIGNED",0);
    }
    void other(long id,Actor actor,String resolution) {
        check(resolution!=null && resolution.strip().length()>=10 && resolution.strip().length()<=300);
        var entry=row("select owner_id,status from cases where id=? for update",id);
        if(!Integer.toString(actor.id()).equals(String.valueOf(entry.get("owner_id")))) throw new Problem(403,"FORBIDDEN");
        if(!"ASSIGNED".equals(entry.get("status"))) throw new Problem(409,"ALREADY_DECIDED");
        db.update("update cases set status='RESOLVED',resolved_at=utc_timestamp(6),resolution=? where id=?",resolution.strip(),id);
    }
}
