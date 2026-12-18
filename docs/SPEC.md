# Support Desk | Training contract

The full target behavior is described below. See [daily work](LABS.md) for what to implement. The starting branch intentionally leaves learner tasks open.


A support team must route employee issues to qualified agents. Multiple agents can see a queue but only one may claim each case. The promised response deadline must survive changes to service settings.

## Roles and reset values

Employees 11 and 12 can browse active services and create or read their own cases. Agents 21 and 22 see cases for enabled routes and their own assigned work. Administrator 31 maintains services and routes. Auditor 41 reads all scoped records. Only eligible agents claim and only the owner resolves.

Department 1 IT has service 11 NET Network with response 60 minutes and 12 VPN Remote Access with response 120. Department 2 Facilities has no service. Agent 21 covers both. Agent 22 covers NET only. Freeze submission at 10:00 Manila on 15 June 2026. Bamboo NET has 30 minutes and only Bamboo has service 199. Cedar has departments but no services or cases. All unqualified examples start in Acacia. Reset before each independent scenario. Use three isolated MySQL schemas. Credentials, routing, audit writer, lookups and authenticated sessions are supplied in the starter.

## Data dictionary

Use BIGINT id primary keys, indexed same-company foreign keys with restricted deletion, bounded text, UTC timestamps and explicit database constraints. Decisions, ownership and terminal timestamps are nullable until the action occurs. Each write and corresponding event commit together. Use the common contract for list envelopes, paging, field errors and action responses.

- **departments and agents** • supplied lookups with id, name and active flag.
- **services** • code unique, name, department_id, response_minutes INT 15–480 in increments of 15 and active.
- **routes** • service_id, agent_id and enabled BOOLEAN. Unique service and agent pair.
- **cases** • service_id, requester_id, subject, details, submitted_at, due_at, status, owner_id nullable, claimed_at, resolved_at, resolution. Index service, status and due time. Keep deadlines as UTC instants.

## Functional rules and endpoint contract

Use the common /api prefix. GET /services and GET /services/{id} serve the directory. POST, PUT and DELETE follow the common directory contract. GET and POST /routes and PUT /routes/{id} manage the related list. GET /cases/{id} applies the same scope as the workflow list. Return persisted records with generated IDs and domain field names in camelCase.

**SD-01** • Admin creates service with code, name, departmentId and responseMinutes. PUT changes name or minutes. Filter by departmentId. Refuse to deactivate while OPEN or ASSIGNED cases exist. Never recalculate existing deadlines.

**SD-02** • Admin creates routes with agentId, serviceId and enabled. PUT changes enabled only. Refuse to disable an agent’s route with unresolved assigned cases. Zero enabled routes make a service unavailable for submission.

**SD-03** • POST /cases needs serviceId, subject of 5–100 trimmed characters and details of 10–500. Set OPEN and compute dueAt by adding calendar minutes to the server submission time. Reject an identical normalized subject for the same requester and service while unresolved. Use a unique active marker.

**SD-04** • POST /cases/{id}/claim takes an empty body. Reject extra owner fields. Lock or conditionally update an OPEN case. Require enabled routing. Store the signed-in agent, ASSIGNED and claimedAt. A second claim conflicts. A disabled or unrelated agent cannot claim: return 409 ROUTE_NOT_ENABLED and leave the case OPEN.

**SD-05** • POST /cases/{id}/resolve requires current owner and resolution of 10–300 trimmed characters. Set RESOLVED and resolvedAt. No reopening. GET /cases supports status and overdue. Overdue means unresolved and now strictly after dueAt. Route changes never transfer ownership.

**SD-06** • Service list shows department, response minutes and availability. Show the employee’s own cases with status and deadline. Agent queue shows due time, overdue text, claim and resolve when permitted. Do not reveal case details through unauthorized totals. Preserve keyboard access, validation feedback, retry and state refresh from the common interface.

**SD-07** • Apply session, permission, audit and isolation rules to every write and read. Test direct API denials. The common release checks apply unchanged.

## Case register

Cases 01–04 cover rule 01, 05–06 cover rule 02, 07–08 cover rule 03, 09–11 cover rules 04–05, and 12–16 cover the interface and cross-cutting rules. Reference cases as SD-AC01 etc. Assert both response and persisted effect. Unless specified, malformed values return 400, domain conflicts 409, role failures 403 and private or missing rows 404.

- **SD-AC01** • Create PRINT with 45 minutes in IT. Rename then refresh. The department remains IT.
- **SD-AC02** • Duplicate net returns 409. Reject 0, 17 and 495 minutes. Accept 15 and 480.
- **SD-AC03** • Refuse to deactivate NET with an OPEN case. With no active work deactivate and verify it leaves the default list.
- **SD-AC04** • Filter IT by “net” for Network only. Facilities has zero. Verify stable paging.
- **SD-AC05** • Add agent 22 to VPN. A duplicate route conflicts. Disable all VPN routes with no active work and block submission.
- **SD-AC06** • After 21 claims NET refuse to disable that route. Agent 22 cannot claim VPN on fresh data.
- **SD-AC07** • Create a NET issue at 10:00. Due at 11:00. A later service edit to 30 minutes does not alter it. Overdue at 11:01, not 11:00.
- **SD-AC08** • Repeat normalized subject while open for 409. Another requester may use it. A resolved case no longer blocks submission.
- **SD-AC09** • Claim NET as 21. Second eligible claim by 22 conflicts. Owner stays 21. No employee can claim.
- **SD-AC10** • Only owner 21 resolves. Nine characters fail. Ten succeed. Resolved cases disappear from overdue. Repeated resolve conflicts.
- **SD-AC11** • Race two eligible agents on OPEN. Only one owner, timestamp and claim event survive. On forced transaction failure the case stays OPEN.
- **SD-AC12** • Check no session, wrong role, allowed role and read-only auditor. Denials never change state or history.
- **SD-AC13** • Read ID 199 from Acacia for 404. Repeat a same-ID write and verify Bamboo unchanged. Cedar directory count is zero. Reject forged identity. Verify another employee cannot read a private record by ID or count.
- **SD-AC14** • Filter the workflow by state. Expect only visible matching rows and total. Verify newest activity first with descending ID tie-break. One event per committed change, none for rollback.
- **SD-AC15** • Create by keyboard, double-click under delay, wait for one save and reload. Retain invalid data, focus the error and provide retry for a failed list. Check 390 and 1280 pixels.
- **SD-AC16** • Smoke the previous and new sandbox image. Verify health, sign-in, a scoped read and a persisted action. Recover to a compatible image and verify data again.

## Scope and revision

Implement just the base flow. No notifications, integrations, external accounts, dashboards or bulk exports. Treat any capstone as a separate assigned extension. If a ticket asks for a new behavior, record the question and have the mentor issue a revision first. Record a failed case, implementation and passing verification for a defect.
