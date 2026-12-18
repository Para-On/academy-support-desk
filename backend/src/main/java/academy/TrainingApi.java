package academy;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api")
class TrainingApi {
    private final JdbcTemplate db;
    private final TrackStore store;
    TrainingApi(JdbcTemplate db, TrackStore store) { this.db = db; this.store = store; }

    // Supplied lookups for directory and route forms and filters.
    @GetMapping("/departments")
    Object departments(@SessionAttribute Actor actor) {
        return Rows.camel(db.queryForList("select id,name from departments order by name"));
    }

    @GetMapping("/agents")
    Object agents(@SessionAttribute Actor actor) {
        return Rows.camel(db.queryForList("select id,name from agents order by name"));
    }

    @GetMapping("/services")
    Object list(@SessionAttribute Actor actor, @RequestParam(defaultValue="") String q) {
        // T10: implement the scoped filters with the supplied Paging.page helper.
        throw Problem.exercise("T10");
    }

    /** Supplied request DTO for T09. Validation and normalization are yours. */
    record ServiceInput(String code, String name, Long departmentId, Integer responseMinutes) {}

    @PostMapping("/services")
    @Allow("admin")
    Object create(@SessionAttribute Actor actor, @RequestBody ServiceInput body) {
        throw Problem.exercise("T09");
    }

    @GetMapping("/services/{id}")
    Object detail(@SessionAttribute Actor actor, @PathVariable long id) {
        store.allowRead(actor,id);
        return Rows.camel(store.row("select * from services where id=?",id));
    }

    @PutMapping("/services/{id}")
    @Allow("admin")
    @Transactional
    Object edit(@SessionAttribute Actor actor, @PathVariable long id, @RequestBody TrackStore.Edit input) {
        store.row("select id from services where id=? for update",id);
        store.edit(id,input);
        store.audit(actor,"services",id,"EDIT",0);
        return detail(actor,id);
    }

    @DeleteMapping("/services/{id}")
    @Allow("admin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void deactivate(@SessionAttribute Actor actor, @PathVariable long id) {
        var old=store.row("select active from services where id=? for update",id);
        if ("0".equals(old.get("active").toString()) || Boolean.FALSE.equals(old.get("active"))) return;
        store.checkDeactivation(id);
        db.update("update services set active=false where id=?",id);
        store.audit(actor,"services",id,"DEACTIVATE",0);
    }

    // Routes are staff data: employees get 403 on the route list and detail.
    static final String ROUTE_COLUMNS = "r.*, s.code service_code, s.name service_name, a.name agent_name";
    static final String ROUTE_FROM = "from routes r join services s on s.id=r.service_id join agents a on a.id=r.agent_id";

    @GetMapping("/routes")
    @Allow({"agent","admin","auditor"})
    Object related(@SessionAttribute Actor actor, @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        String like = "%" + q.strip() + "%";
        return Paging.page(db, ROUTE_COLUMNS, ROUTE_FROM + " where s.code like ? or s.name like ? or a.name like ?",
                "r.id", List.of(like, like, like), page, size);
    }

    @GetMapping("/routes/{id}")
    @Allow({"agent","admin","auditor"})
    Object relatedDetail(@SessionAttribute Actor actor, @PathVariable long id) {
        return Rows.camel(store.row("select " + ROUTE_COLUMNS + " " + ROUTE_FROM + " where r.id=?",id));
    }

    @PostMapping("/routes")
    @Allow("admin")
    Object addRelated(@SessionAttribute Actor actor, @RequestBody Map<String,Object> body) {
        throw Problem.exercise("T16");
    }

    @PutMapping("/routes/{id}")
    @Allow("admin")
    @Transactional
    Object updateRelated(@SessionAttribute Actor actor, @PathVariable long id, @RequestBody TrackStore.Change input) {
        var current=store.row("select * from routes where id=? for update",id);
        store.change(id,current,input);
        store.audit(actor,"routes",id,"EDIT",0);
        return relatedDetail(actor,id);
    }

    @PostMapping("/cases")
    @Allow("employee")
    Object submit(@SessionAttribute Actor actor, @RequestBody Map<String,Object> body) {
        throw Problem.exercise("T19");
    }

    @GetMapping("/cases")
    Object scoped(@SessionAttribute Actor actor) {
        // T24: fail closed until a role-scoped query is implemented.
        throw Problem.exercise("T24");
    }

    @PostMapping("/cases/{id}/claim")
    @Transactional
    Object decide(@SessionAttribute Actor actor, @PathVariable long id) {
        // T23: add and test a server role check here before enabling the action.
        // T20: lock with store.lockOpen(id) and store.lockRoute(serviceId, agentId), check the route is
        //      enabled (if not, 409 ROUTE_NOT_ENABLED, SD-04), then call store.writeDecision(lockedCase, actor).
        throw Problem.exercise("T20");
    }

    record NoteInput(String resolution) {}
    @PostMapping("/cases/{id}/resolve")
    @Allow("agent")
    @Transactional
    Object other(@SessionAttribute Actor actor, @PathVariable long id, @RequestBody NoteInput input) {
        store.other(id, actor, input.resolution());
        store.audit(actor,"cases",id,"RESOLVED",0);
        return Rows.camel(store.row("select * from cases where id=?",id));
    }

    @GetMapping("/events")
    @Allow({"admin","auditor"})
    Object events(@SessionAttribute Actor actor) {
        return Rows.camel(db.queryForList("select * from events order by occurred_at desc,id desc limit 100"));
    }
}
