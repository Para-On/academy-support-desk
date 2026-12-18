package academy;

import java.sql.Timestamp;

/** Supplied fixture builders for SD tests. Each returns the new row's id. Call LabData.reset() first. */
final class Fixtures {
    private final LabData lab;
    Fixtures(LabData lab) { this.lab = lab; }

    /**
     * An OPEN case submitted at the frozen clock (TrackStore.NOW) with dueAt from the service's response minutes,
     * inserted directly so workflow tests do not depend on your submit code.
     */
    long openCase(String company, long requesterId, long serviceId, String subject) {
        return lab.in(company, () -> {
            lab.db.update("insert into cases(service_id,requester_id,subject,details,submitted_at,due_at)"
                    + " select id,?,?,?,?,? + interval response_minutes minute from services where id=?",
                    requesterId, subject, "Fixture case details", Timestamp.from(TrackStore.NOW),
                    Timestamp.from(TrackStore.NOW), serviceId);
            return lab.db.queryForObject("select max(id) from cases", Long.class);
        });
    }

    /** An ASSIGNED case owned by one agent, for resolve and route-dependency tests. */
    long assignedCase(String company, long requesterId, long serviceId, String subject, long ownerId) {
        long id = openCase(company, requesterId, serviceId, subject);
        lab.in(company, () -> lab.db.update(
                "update cases set status='ASSIGNED',owner_id=?,claimed_at=utc_timestamp(6) where id=?", ownerId, id));
        return id;
    }

    String status(String company, long caseId) {
        return lab.in(company, () -> lab.db.queryForObject("select status from cases where id=?", String.class, caseId));
    }

    /** The owning agent id, or null while the case is unclaimed. */
    Long owner(String company, long caseId) {
        return lab.in(company, () -> lab.db.queryForObject("select owner_id from cases where id=?", Long.class, caseId));
    }

    String dueAt(String company, long caseId) {
        return lab.in(company, () -> lab.db.queryForObject("select cast(due_at as char) from cases where id=?", String.class, caseId));
    }
}
