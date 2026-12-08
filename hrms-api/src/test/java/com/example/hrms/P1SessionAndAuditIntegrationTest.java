package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class P1SessionAndAuditIntegrationTest extends AbstractIntegrationTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ADMIN_EMAIL = "test-admin@hrms.local";
    private static final String PASSWORD = "Password@123";

    @Autowired
    WebApplicationContext context;
    @Autowired
    JdbcTemplate jdbc;
    private TestClient client;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        client = new TestClient(context);
        admin = client.login(ADMIN_EMAIL, "Admin@12345");
        assertThat(admin).isNotBlank();
    }

    @Test
    void refreshRotatesAndStoresOnlyHashes() throws Exception {
        var employee = employee();
        var first = login(employee.email(), PASSWORD);
        assertThat(Base64.getUrlDecoder().decode(first.refresh())).hasSize(64);
        var second = session(refresh(first.refresh()));
        assertThat(second.refresh()).isNotEqualTo(first.refresh());
        assertThat(second.access()).isNotEqualTo(first.access());
        result(client.get("/auth/me", second.access()), 200);
        assertThat(jdbc.queryForObject("""
                SELECT replaced_by_hash FROM refresh_tokens WHERE token_hash = ? AND revoked_at IS NOT NULL
                """, String.class, hash(first.refresh()))).isEqualTo(hash(second.refresh()));
        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_tokens WHERE employee_id = ?", String.class,
                employee.id())).containsExactlyInAnyOrder(hash(first.refresh()), hash(second.refresh()));
    }

    @Test
    void reusingAnOldTokenRevokesAllSessionsAndCommitsBefore401() throws Exception {
        var employee = employee();
        var first = login(employee.email(), PASSWORD);
        var independent = login(employee.email(), PASSWORD);
        var rotated = session(refresh(first.refresh()));
        assertThat(refresh(first.refresh()).getResponse().getStatus()).isEqualTo(401);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM refresh_tokens WHERE employee_id = ? AND revoked_at IS NULL
                """, Integer.class, employee.id())).isZero();
        assertThat(refresh(rotated.refresh()).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(independent.refresh()).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void concurrentRotationIssuesOneReplacementAndDetectsReuse() throws Exception {
        var employee = employee();
        var first = login(employee.email(), PASSWORD);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> refresh(first.refresh()));
            var two = pool.submit(() -> refresh(first.refresh()));
            var responseA = one.get(10, TimeUnit.SECONDS);
            var responseB = two.get(10, TimeUnit.SECONDS);
            assertThat(new int[] {responseA.getResponse().getStatus(), responseB.getResponse().getStatus()})
                    .containsExactlyInAnyOrder(200, 401);
            var rotated = session(responseA.getResponse().getStatus() == 200 ? responseA : responseB);
            assertThat(refresh(rotated.refresh()).getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Test
    void passwordChangeAndEmployeeLockRevokeRefreshSessions() throws Exception {
        var employee = employee();
        var original = login(employee.email(), PASSWORD);
        var other = login(employee.email(), PASSWORD);
        result(client.post("/auth/change-password", original.access(),
                Map.of("oldPassword", PASSWORD, "newPassword", "NewPassword@123")), 200);
        assertThat(refresh(original.refresh()).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(other.refresh()).getResponse().getStatus()).isEqualTo(401);
        var newSession = login(employee.email(), "NewPassword@123");
        result(client.get("/auth/me", newSession.access()), 200);
        result(client.patch("/employees/" + employee.id() + "/status?status=INACTIVE", admin), 200);
        assertThat(refresh(newSession.refresh()).getResponse().getStatus()).isEqualTo(401);
        assertThat(client.get("/auth/me", newSession.access()).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void logoutRevokesOnlyTheSuppliedRefreshTokenOwnedByTheCaller() throws Exception {
        var employee = employee();
        var another = employee();
        var first = login(employee.email(), PASSWORD);
        var second = login(employee.email(), PASSWORD);
        var foreign = login(another.email(), PASSWORD);
        result(client.post("/auth/log-out", first.access(), Map.of("refreshToken", foreign.refresh())), 200);
        assertThat(client.get("/auth/me", first.access()).getResponse().getStatus()).isEqualTo(401);
        session(refresh(foreign.refresh()));
        result(client.post("/auth/logout", second.access(), Map.of("refreshToken", first.refresh())), 200);
        assertThat(refresh(first.refresh()).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void auditLogsFilterByActorActionTargetAndBusinessDate() throws Exception {
        var employee = employee();
        var employeeSession = login(employee.email(), PASSWORD);
        UUID actorId = jdbc.queryForObject("SELECT employee_id FROM employees WHERE email = ?", UUID.class, ADMIN_EMAIL);
        var date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        result(client.put("/employees/" + employee.id(), admin, Map.of("fullName", "Updated audit fixture")), 200);
        result(client.patch("/employees/" + employee.id() + "/status?status=INACTIVE", admin), 200);
        var filters = "?action=EMPLOYEE_STATUS_CHANGED&actorEmployeeId=" + actorId
                + "&targetType=EMPLOYEE&fromDate=" + date + "&toDate=" + date + "&size=100";
        var entries = result(client.get("/admin/audit-logs" + filters, admin), 200).path("content");
        JsonNode match = null;
        for (JsonNode entry : entries) {
            if (employee.id().toString().equals(entry.path("targetId").asText())) {
                match = entry;
                break;
            }
        }
        assertThat(match).isNotNull();
        assertThat(match.path("actorEmail").asText()).isEqualTo(ADMIN_EMAIL);
        assertThat(match.path("metadataJson").path("status").asText()).isEqualTo("INACTIVE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE target_id = ? AND action = ?",
                Integer.class, employee.id().toString(), "EMPLOYEE_IDENTITY_UPDATED")).isEqualTo(1);
        var activeEmployee = login(employee().email(), PASSWORD);
        assertThat(client.get("/admin/audit-logs", activeEmployee.access()).getResponse().getStatus()).isEqualTo(403);
        assertThat(client.get("/admin/audit-logs", employeeSession.access()).getResponse().getStatus()).isEqualTo(401);
    }

    private Employee employee() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        String email = "p1-" + suffix + "@hrms.local";
        var created = result(client.post("/employees", admin, Map.of(
                "employeeCode", "P1-" + suffix, "fullName", "P1 Test",
                "email", email, "password", PASSWORD, "hireDate", "2025-01-01")), 201);
        return new Employee(UUID.fromString(created.path("employeeId").asText()), email);
    }

    private Session login(String email, String password) throws Exception {
        return session(client.post("/auth/log-in", null, Map.of("username", email, "password", password)));
    }

    private MvcResult refresh(String token) throws Exception {
        return client.post("/auth/refresh", null, Map.of("refreshToken", token));
    }

    private Session session(MvcResult response) throws Exception {
        var result = result(response, 200);
        assertThat(result.path("refreshTokenExpiresAt").isMissingNode()).isFalse();
        assertThat(result.path("authenticated").asBoolean()).isTrue();
        return new Session(result.path("token").asText(), result.path("refreshToken").asText());
    }

    private JsonNode result(MvcResult response, int status) throws Exception {
        assertThat(response.getResponse().getStatus()).isEqualTo(status);
        var body = JSON.readTree(response.getResponse().getContentAsByteArray());
        assertThat(body.path("code").asInt()).isEqualTo(1000);
        return body.path("result");
    }

    private String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.US_ASCII)));
    }

    private record Employee(UUID id, String email) {}
    private record Session(String access, String refresh) {}
}
