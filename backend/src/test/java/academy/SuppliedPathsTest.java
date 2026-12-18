package academy;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/** Checks the supplied (not learner) routes against the contract. Runs in CI with LAB_MYSQL=1. */
@EnabledIfEnvironmentVariable(named = "LAB_MYSQL", matches = "1")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SuppliedPathsTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    LabData lab;
    Fixtures fx;

    @BeforeEach void reset() { lab = new LabData(db); fx = new Fixtures(lab); lab.reset(); }

    @Test void supplyResolveOnlyByTheOwnerAndOnlyOnce() throws Exception {
        long id = fx.assignedCase("acacia", 11, 11, "Printer offline", 21);
        String due = fx.dueAt("acacia", id);
        var owner = new LabClient(port).as("acacia", 21);
        assertEquals(403, new LabClient(port).as("acacia", 22).post("/cases/" + id + "/resolve",
                "{\"resolution\":\"Restarted the router\"}").status());
        var nine = owner.post("/cases/" + id + "/resolve", "{\"resolution\":\" 123456789 \"}");
        assertEquals(400, nine.status());
        assertTrue(nine.body().contains("\"resolution\""), nine.body());
        var ok = owner.post("/cases/" + id + "/resolve", "{\"resolution\":\"1234567890\"}");
        assertEquals(200, ok.status(), ok.body());
        assertTrue(ok.body().contains("\"status\":\"RESOLVED\"") && ok.body().contains("\"resolvedAt\""), ok.body());
        assertEquals(due, fx.dueAt("acacia", id));
        var again = owner.post("/cases/" + id + "/resolve", "{\"resolution\":\"1234567890\"}");
        assertEquals(409, again.status());
        assertTrue(again.body().contains("ALREADY_DECIDED"), again.body());
        assertEquals(1, lab.count("acacia", "select count(*) from events where action='RESOLVED'"));
    }

    @Test void roleIsCheckedBeforeTheBody() throws Exception {
        long id = fx.assignedCase("acacia", 11, 11, "Printer offline", 21);
        var employee = new LabClient(port).as("acacia", 11);
        assertEquals(403, employee.post("/cases/" + id + "/resolve", "{not json").status());
        assertEquals(403, employee.put("/routes/1", "{not json").status());
        assertEquals(403, new LabClient(port).as("acacia", 21).put("/services/11", "{not json").status());
    }

    @Test void editUsesTheContractEnvelope() throws Exception {
        var admin = new LabClient(port).as("acacia", 31);
        var tooLong = admin.put("/services/12", "{\"name\":\"" + "R".repeat(101) + "\",\"responseMinutes\":120}");
        assertEquals(400, tooLong.status());
        assertTrue(tooLong.body().contains("\"name\""), tooLong.body());
        var minutes = admin.put("/services/12", "{\"name\":\"Remote Access\",\"responseMinutes\":17}");
        assertEquals(400, minutes.status());
        assertTrue(minutes.body().contains("\"responseMinutes\""), minutes.body());
        var renamed = admin.put("/services/12", "{\"name\":\" Remote Desk \",\"responseMinutes\":90}");
        assertEquals(200, renamed.status(), renamed.body());
        assertTrue(renamed.body().contains("\"name\":\"Remote Desk\"") && renamed.body().contains("\"responseMinutes\":90"),
                renamed.body());
        assertEquals(400, admin.put("/routes/2", "{\"enabled\":null}").status());
    }

    @Test void routeWithAssignedWorkCannotBeDisabled() throws Exception {
        fx.assignedCase("acacia", 11, 11, "Printer offline", 21);
        var admin = new LabClient(port).as("acacia", 31);
        var blocked = admin.put("/routes/1", "{\"enabled\":false}");
        assertEquals(409, blocked.status());
        assertTrue(blocked.body().contains("DEPENDENT_RECORD"), blocked.body());
        var disabled = admin.put("/routes/2", "{\"enabled\":false}");
        assertEquals(200, disabled.status(), disabled.body());
        assertTrue(disabled.body().contains("\"enabled\":false") && disabled.body().contains("\"serviceId\":12"), disabled.body());
        assertEquals(1, lab.count("acacia", "select count(*) from routes where enabled=1 and service_id=11 and agent_id=21"));
    }

    @Test void listsLookupsAndMissingRoutes() throws Exception {
        var agent = new LabClient(port).as("acacia", 21);
        var page = agent.get("/routes?size=1&page=1");
        assertEquals(200, page.status());
        assertTrue(page.body().contains("\"total\":3") && page.body().contains("\"size\":1")
                && page.body().contains("\"agentId\""), page.body());
        assertTrue(agent.get("/routes?q=vpn").body().contains("\"total\":1"));
        assertEquals(400, agent.get("/routes?size=0").status());
        var employee = new LabClient(port).as("acacia", 11);
        assertEquals(403, employee.get("/routes").status());
        assertTrue(employee.get("/departments").body().contains("Facilities"));
        assertTrue(employee.get("/agents").body().contains("Sam"));
        assertEquals(404, agent.get("/routes/199").status());
        assertEquals(404, employee.get("/services/199").status());
        assertTrue(employee.get("/services/11").body().contains("\"responseMinutes\":60"));
        assertTrue(employee.get("/nope").body().contains("\"code\":\"NOT_FOUND\""));
    }
}
