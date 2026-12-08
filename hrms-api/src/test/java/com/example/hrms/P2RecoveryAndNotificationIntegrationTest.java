package com.example.hrms;

import com.example.hrms.features.notification.EmailDelivery;
import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Import(P2RecoveryAndNotificationIntegrationTest.CaptureConfig.class)
class P2RecoveryAndNotificationIntegrationTest extends AbstractIntegrationTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PASSWORD = "Password@123";
    private static final String ADMIN = "test-admin@hrms.local";

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired MailCapture mail;
    private TestClient client;
    private String adminToken;

    @BeforeEach
    void setup() throws Exception {
        client = new TestClient(context);
        adminToken = client.login(ADMIN, "Admin@12345");
        assertThat(adminToken).isNotBlank();
    }

    @Test
    void forgotUsesSameResponseAndLimitsRequestsForUnknownAddressesToo() throws Exception {
        var employee = employee();
        String missing = "missing-" + UUID.randomUUID() + "@hrms.local";
        var knownResponse = forgot(employee.email());
        var missingResponse = forgot(missing);
        assertThat(body(knownResponse, 200)).isEqualTo(body(missingResponse, 200));
        assertThat(body(knownResponse, 200).path("code").asInt()).isEqualTo(1000);
        for (int i = 0; i < 4; i++) {
            assertThat(forgot(missing).getResponse().getStatus()).isEqualTo(200);
        }
        assertThat(body(forgot(missing), 429).path("code").asInt()).isEqualTo(1097);
        assertThat(mail.await(employee.email()).text()).contains("/reset-password?token=");
    }

    @Test
    void latestResetTokenIsHashedSingleUseAndRevokesExistingSessions() throws Exception {
        var employee = employee();
        var firstSession = login(employee.email(), PASSWORD);
        var secondSession = login(employee.email(), PASSWORD);
        assertThat(forgot(employee.email()).getResponse().getStatus()).isEqualTo(200);
        String oldToken = resetToken(mail.await(employee.email()));
        assertThat(forgot(employee.email()).getResponse().getStatus()).isEqualTo(200);
        String token = resetToken(mail.await(employee.email()));
        assertThat(token).isNotEqualTo(oldToken);
        assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
        assertThat(jdbc.queryForObject("""
                SELECT token_hash FROM password_reset_tokens WHERE employee_id = ? AND used_at IS NULL
                """, String.class, employee.id())).isEqualTo(hash(token));
        assertThat(reset(oldToken, "Changed@123").getResponse().getStatus()).isEqualTo(400);
        assertThat(reset(token, "short").getResponse().getStatus()).isEqualTo(400);
        assertThat(reset(token, "Changed@123").getResponse().getStatus()).isEqualTo(200);
        assertThat(body(reset(token, "Changed@123"), 400).path("code").asInt()).isEqualTo(1098);
        assertThat(client.login(employee.email(), PASSWORD)).isNull();
        String newAccess = login(employee.email(), "Changed@123").path("token").asText();
        assertThat(client.get("/auth/me", newAccess).getResponse().getStatus()).isEqualTo(200);

        for (JsonNode session : new JsonNode[] {firstSession, secondSession}) {
            assertThat(client.get("/auth/me", session.path("token").asText()).getResponse().getStatus()).isEqualTo(401);
            assertThat(jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM refresh_tokens WHERE token_hash = ?",
                    Boolean.class, hash(session.path("refreshToken").asText()))).isTrue();
        }
    }

    @Test
    void leaveSubmissionNotifiesDirectManagerAndOnlyOwnersCanReadTheirInbox() throws Exception {
        var manager = employee();
        var requester = employee();
        var outsider = employee();
        jdbc.update("""
                INSERT INTO employee_roles (employee_id, role_id)
                SELECT ?, role_id FROM roles WHERE role_code = 'MANAGER'
                """, manager.id());
        UUID department = jdbc.queryForObject("""
                INSERT INTO departments (department_name, department_code, manager_id)
                VALUES (?, ?, ?) RETURNING department_id
                """, UUID.class, "P2 " + requester.id(), code(), manager.id());
        jdbc.update("UPDATE employees SET department_id = ? WHERE employee_id IN (?, ?)",
                department, requester.id(), manager.id());
        UUID shift = shift();
        UUID assignment = jdbc.queryForObject("""
                INSERT INTO employee_shift_assignments (employee_id, shift_id, effective_from)
                VALUES (?, ?, DATE '2026-01-01') RETURNING assignment_id
                """, UUID.class, requester.id(), shift);
        jdbc.update("INSERT INTO shift_assignment_days (assignment_id, day_of_week) VALUES (?, 1)", assignment);
        UUID annual = jdbc.queryForObject("SELECT leave_type_id FROM leave_types WHERE type_code = 'ANNUAL'", UUID.class);
        result(client.post("/leave-balances/allocate?employeeId=" + requester.id()
                + "&leaveTypeId=" + annual + "&year=2027&days=12", adminToken, null), 200);

        String ownerToken = client.login(requester.email(), PASSWORD);
        String managerToken = client.login(manager.email(), PASSWORD);
        String outsiderToken = client.login(outsider.email(), PASSWORD);
        String leave = result(client.post("/leave-requests", ownerToken, Map.of(
                "leaveTypeId", annual, "startDate", "2027-01-04", "endDate", "2027-01-04",
                "reason", "Private test reason")), 201).path("requestId").asText();
        var managerInbox = result(client.get("/me/notifications?unreadOnly=true&page=0&size=1", managerToken), 200);
        var submitted = managerInbox.path("content").get(0);
        assertThat(managerInbox.path("unreadCount").asInt()).isEqualTo(1);
        assertThat(submitted.path("type").asText()).isEqualTo("LEAVE_SUBMITTED");
        assertThat(submitted.path("referenceId").asText()).isEqualTo(leave);
        assertThat(submitted.path("message").asText()).doesNotContain("Private test reason");
        String managerRead = "/me/notifications/" + submitted.path("id").asText() + "/read";
        assertThat(client.patch(managerRead, outsiderToken).getResponse().getStatus()).isEqualTo(404);
        assertThat(result(client.get("/me/notifications", outsiderToken), 200).path("content").isEmpty()).isTrue();
        result(client.patch(managerRead, managerToken), 200);
        result(client.patch(managerRead, managerToken), 200);
        var read = result(client.get("/me/notifications", managerToken), 200);
        assertThat(read.path("unreadCount").asInt()).isZero();
        assertThat(read.path("content").get(0).path("isRead").asBoolean()).isTrue();

        result(client.post("/leave-requests/" + leave + "/decision", managerToken, Map.of("decision", "APPROVED")), 200);
        var ownerInbox = result(client.get("/me/notifications", ownerToken), 200);
        assertThat(ownerInbox.path("content").get(0).path("type").asText()).isEqualTo("LEAVE_APPROVED");
        assertThat(result(client.patch("/me/notifications/read-all", outsiderToken), 200)
                .path("updatedCount").asInt()).isZero();
        assertThat(result(client.patch("/me/notifications/read-all", ownerToken), 200)
                .path("updatedCount").asInt()).isEqualTo(1);
        assertThat(result(client.get("/me/notifications?unreadOnly=true", ownerToken), 200)
                .path("unreadCount").asInt()).isZero();
        assertThat(mail.await(manager.email()).subject()).isEqualTo("Đơn nghỉ phép mới");
        assertThat(mail.await(requester.email()).subject()).isEqualTo("Kết quả đơn nghỉ phép");
    }

    @Test
    void attendanceAdjustmentUsesApproverFallbackAndNotifiesTheRequesterOfRejection() throws Exception {
        var employee = employee();
        UUID attendance = jdbc.queryForObject("""
                INSERT INTO attendances (employee_id, shift_id, work_date, status)
                VALUES (?, ?, DATE '2027-01-04', 'OPEN') RETURNING attendance_id
                """, UUID.class, employee.id(), shift());
        String token = client.login(employee.email(), PASSWORD);
        String adjustment = result(client.post("/attendance-adjustments", token,
                Map.of("attendanceId", attendance, "reason", "Correction", "requestedCheckIn", "2027-01-04T01:00:00Z")),
                201).path("adjustmentId").asText();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notifications WHERE type = 'ATTENDANCE_ADJUSTMENT_SUBMITTED' AND reference_id = ?
                """, Integer.class, adjustment)).isPositive();
        result(client.post("/attendance-adjustments/" + adjustment + "/decision", adminToken,
                Map.of("decision", "REJECTED")), 200);
        var notice = result(client.get("/me/notifications", token), 200).path("content").get(0);
        assertThat(notice.path("type").asText()).isEqualTo("ATTENDANCE_ADJUSTMENT_DECIDED");
        assertThat(notice.path("referenceId").asText()).isEqualTo(adjustment);
        assertThat(notice.path("message").asText()).contains("từ chối");
    }

    private MvcResult forgot(String email) throws Exception {
        return client.post("/auth/forgot-password", null, Map.of("email", email));
    }

    private MvcResult reset(String token, String password) throws Exception {
        return client.post("/auth/reset-password", null, Map.of("token", token, "newPassword", password));
    }

    private JsonNode login(String email, String password) throws Exception {
        return result(client.post("/auth/log-in", null, Map.of("username", email, "password", password)), 200);
    }

    private Employee employee() throws Exception {
        String code = code();
        String email = code.toLowerCase(java.util.Locale.ROOT) + "@hrms.local";
        var employee = result(client.post("/employees", adminToken, Map.of("employeeCode", code, "fullName", "P2 Test",
                "email", email, "password", PASSWORD, "hireDate", "2026-01-01")), 201);
        return new Employee(UUID.fromString(employee.path("employeeId").asText()), email);
    }

    private UUID shift() {
        String code = code();
        return jdbc.queryForObject("""
                INSERT INTO work_shifts (shift_code, shift_name, start_time, end_time)
                VALUES (?, ?, TIME '08:00', TIME '17:00') RETURNING shift_id
                """, UUID.class, code, code);
    }

    private String code() {
        return "P2-" + UUID.randomUUID().toString().substring(0, 12);
    }

    private JsonNode result(MvcResult response, int status) throws Exception {
        var body = body(response, status);
        assertThat(body.path("code").asInt()).isEqualTo(1000);
        return body.path("result");
    }

    private JsonNode body(MvcResult response, int status) throws Exception {
        assertThat(response.getResponse().getStatus()).isEqualTo(status);
        return JSON.readTree(response.getResponse().getContentAsByteArray());
    }

    private String resetToken(EmailDelivery.Message message) {
        return message.text().substring(message.text().lastIndexOf("?token=") + "?token=".length());
    }

    private String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.US_ASCII)));
    }

    record Employee(UUID id, String email) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class CaptureConfig {
        @Bean
        MailCapture mailCapture() {
            return new MailCapture();
        }
    }

    static class MailCapture {
        private final Map<String, BlockingQueue<EmailDelivery.Message>> messages = new ConcurrentHashMap<>();

        @TransactionalEventListener
        public void capture(EmailDelivery.Message message) {
            queue(message.recipient()).add(message);
        }

        EmailDelivery.Message await(String email) throws InterruptedException {
            var message = queue(email).poll(8, TimeUnit.SECONDS);
            assertThat(message).isNotNull();
            return message;
        }

        private BlockingQueue<EmailDelivery.Message> queue(String email) {
            return messages.computeIfAbsent(email, ignored -> new LinkedBlockingQueue<>());
        }
    }
}
