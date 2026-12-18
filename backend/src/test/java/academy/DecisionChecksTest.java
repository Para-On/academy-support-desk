package academy;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Prepared race, rollback and role checks for POST /api/cases/{id}/claim.
 * They fail on the starter by design. Remove each @Disabled when its ticket says so, run them, and explain the result.
 */
@EnabledIfEnvironmentVariable(named = "LAB_MYSQL", matches = "1")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DecisionChecksTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    LabData lab;
    Fixtures fx;

    @BeforeEach void reset() { lab = new LabData(db); fx = new Fixtures(lab); lab.reset(); }
    @AfterEach void disarm() { Faults.disarm(); }

    @Disabled("T20: remove after your claim action works")
    @Test void twoAgentsClaimAtOnceAndOnlyAnEnabledRouteClaims() throws Exception {
        long net = fx.openCase("acacia", 11, 11, "Network down");
        long other = fx.openCase("bamboo", 11, 11, "Network down");
        String due = fx.dueAt("acacia", net);
        var alex = new LabClient(port).as("acacia", 21);
        var sam = new LabClient(port).as("acacia", 22);
        var replies = TwoClients.race(() -> alex.post("/cases/" + net + "/claim", null),
                () -> sam.post("/cases/" + net + "/claim", null));
        var codes = new TreeSet<Integer>();
        replies.forEach(r -> codes.add(r.status()));
        assertEquals(Set.of(200, 409), codes, replies.toString());
        assertTrue(replies.stream().anyMatch(r -> r.status() == 409 && r.body().contains("ALREADY_DECIDED")), replies.toString());
        long winner = replies.get(0).status() == 200 ? 21 : 22;
        assertEquals("ASSIGNED", fx.status("acacia", net));
        assertEquals(winner, fx.owner("acacia", net));
        assertEquals(due, fx.dueAt("acacia", net));
        assertEquals(1, lab.count("acacia", "select count(*) from events where action='ASSIGNED'"));
        assertEquals("OPEN", fx.status("bamboo", other));
        assertNull(fx.owner("bamboo", other));
        assertEquals(0, lab.count("bamboo", "select count(*) from events"));

        // SD-AC06: agent 22 has no route for VPN, so the claim is refused and nothing changes.
        long vpn = fx.openCase("acacia", 12, 12, "VPN refuses login");
        var refused = sam.post("/cases/" + vpn + "/claim", null);
        assertEquals(409, refused.status(), refused.body());
        assertTrue(refused.body().contains("ROUTE_NOT_ENABLED"), refused.body());
        assertEquals("OPEN", fx.status("acacia", vpn));
        assertNull(fx.owner("acacia", vpn));
        assertEquals(1, lab.count("acacia", "select count(*) from events"));
    }

    @Disabled("T20: remove after your claim action works")
    @Test void aFailureBeforeCommitChangesNothing() throws Exception {
        long id = fx.openCase("acacia", 11, 11, "Network down");
        Faults.arm("decision");
        var reply = new LabClient(port).as("acacia", 21).post("/cases/" + id + "/claim", null);
        assertEquals(500, reply.status(), reply.body());
        assertEquals("OPEN", fx.status("acacia", id));
        assertNull(fx.owner("acacia", id));
        assertEquals(0, lab.count("acacia", "select count(*) from events"));
    }

    @Disabled("T23: remove after you add the server role check")
    @ParameterizedTest(name = "actor {0} cannot claim")
    @ValueSource(ints = {11, 12, 31, 41})
    void onlyAnAgentClaims(int actor) throws Exception {
        long id = fx.openCase("acacia", 11, 11, "Network down");
        assertEquals(403, new LabClient(port).as("acacia", actor).post("/cases/" + id + "/claim", null).status());
        assertEquals(401, new LabClient(port).post("/cases/" + id + "/claim", null).status());
        assertEquals("OPEN", fx.status("acacia", id));
        assertNull(fx.owner("acacia", id));
        assertEquals(0, lab.count("acacia", "select count(*) from events"));
    }
}
