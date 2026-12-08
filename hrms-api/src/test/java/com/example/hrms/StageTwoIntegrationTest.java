package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StageTwoIntegrationTest extends AbstractIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PASSWORD = "Password@123";
    private static TestClient client;
    private static JdbcTemplate jdbc;
    private static String admin;

    @BeforeAll
    static void setup(ApplicationContext context) throws Exception {
        client = new TestClient((WebApplicationContext) context);
        jdbc = context.getBean(JdbcTemplate.class);
        admin = client.login("test-admin@hrms.local", "Admin@12345");
        assertThat(admin).isNotBlank();
    }

    @Test
    void locationAndPolicyCrudValidatesCoordinatesAndLinkedGeofences() throws Exception {
        var hr = employee(null, "HR");
        var key = key();
        var location = new HashMap<String, Object>(Map.of(
                "locationCode", key, "locationName", "Văn phòng", "latitude", 91, "longitude", 106.7));
        assertThat(client.post("/work-locations", admin, location).getResponse().getStatus()).isEqualTo(400);
        location.put("latitude", 10.7);
        assertThat(client.post("/work-locations", hr.token(), location).getResponse().getStatus()).isEqualTo(403);
        String locationId = result(client.post("/work-locations", admin, location).getResponse(), 201)
                .path("locationId").asText();
        assertThat(result(client.get("/work-locations/" + locationId, hr.token()).getResponse(), 200)
                .path("latitude").asDouble()).isEqualTo(10.7);
        location.put("locationName", "Văn phòng mới");
        assertThat(result(client.put("/work-locations/" + locationId, admin, location).getResponse(), 200)
                .path("locationName").asText()).isEqualTo("Văn phòng mới");

        var policy = new HashMap<String, Object>(Map.of(
                "policyCode", key, "policyName", "Policy test", "requireFace", true, "requireLiveness", true,
                "requireGps", true, "maxGpsAccuracyMeters", 100, "faceMatchThreshold", 0.80,
                "effectiveFrom", "2001-01-01", "effectiveTo", "2001-01-31"));
        policy.put("locations", List.of(Map.of("locationId", locationId, "allowedRadiusMeters", 0)));
        assertThat(client.post("/attendance-policies", admin, policy).getResponse().getStatus()).isEqualTo(400);
        policy.put("locations", List.of(Map.of("locationId", locationId, "allowedRadiusMeters", 180)));
        String policyId = result(client.post("/attendance-policies", admin, policy).getResponse(), 201)
                .path("policyId").asText();
        assertThat(result(client.get("/attendance-policies/" + policyId, hr.token()).getResponse(), 200)
                .path("locations").get(0).path("allowedRadiusMeters").asInt()).isEqualTo(180);
        assertThat(result(client.get("/attendance-policies", admin).getResponse(), 200)
                .path("totalElements").asLong()).isGreaterThanOrEqualTo(1);
        policy.remove("locations");
        policy.put("maxGpsAccuracyMeters", 80);
        var updated = result(client.put("/attendance-policies/" + policyId, admin, policy).getResponse(), 200);
        assertThat(updated.path("maxGpsAccuracyMeters").asInt()).isEqualTo(80);
        assertThat(updated.path("locations").get(0).path("locationId").asText()).isEqualTo(locationId);
        policy.put("policyCode", key());
        assertThat(client.post("/attendance-policies", admin, policy).getResponse().getStatus()).isEqualTo(400);
        assertThat(result(client.delete("/attendance-policies/" + policyId, admin).getResponse(), 200)
                .path("status").asText()).isEqualTo("INACTIVE");
        assertThat(result(client.delete("/work-locations/" + locationId, admin).getResponse(), 200)
                .path("status").asText()).isEqualTo("INACTIVE");
    }

    @Test
    void biometricAdminIsRestrictedAndAuditsTheHrActor() throws Exception {
        var employee = employee(null, null);
        var hr = employee(null, "HR");
        var path = "/admin/biometric/employees/" + employee.id();
        assertThat(client.get(path, employee.token()).getResponse().getStatus()).isEqualTo(403);
        result(client.post("/biometric/consent", employee.token(), Map.of()).getResponse(), 201);
        var enrollment = Map.of("embeddingBase64", Base64.getEncoder().encodeToString(new byte[4]),
                "dimension", 1, "modelVersion", "test-v1");
        result(client.post("/biometric/enroll", employee.token(), enrollment).getResponse(), 201);
        result(client.post("/biometric/enroll", employee.token(), enrollment).getResponse(), 201);
        var detail = client.get(path, hr.token()).getResponse();
        assertThat(result(detail, 200).path("employee").path("consentStatus").asText()).isEqualTo("RECORDED");
        assertThat(detail.getContentAsString()).doesNotContain("embedding", "ciphertext", "encryptionKeyVersion");
        assertThat(result(client.get("/admin/biometric/employees", hr.token()).getResponse(), 200)
                .path("totalElements").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(client.delete(path + "/purge", hr.token()).getResponse().getStatus()).isEqualTo(400);
        assertThat(result(client.post(path + "/revoke?reason=offboarding", hr.token(), null).getResponse(), 200)
                .path("affectedProfiles").asInt()).isEqualTo(1);
        assertThat(result(client.delete(path + "/purge", hr.token()).getResponse(), 200)
                .path("affectedProfiles").asInt()).isEqualTo(2);
        assertThat(result(client.delete(path + "/purge", hr.token()).getResponse(), 200)
                .path("affectedProfiles").asInt()).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM employee_biometric_profiles
                WHERE employee_id = ? AND status = 'PURGED' AND octet_length(embedding_ciphertext) = 1
                """, Integer.class, employee.id())).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM biometric_profile_history WHERE employee_id = ? AND performed_by = ?
                """, Integer.class, employee.id(), hr.id())).isEqualTo(3);
    }

    @Test
    void exportsIncludeBomEscapeCellsAndRespectReportScope() throws Exception {
        var department = department();
        var manager = employee(department, "MANAGER");
        var otherDepartment = department();
        var outsider = employee(otherDepartment, null);
        var shift = jdbc.queryForObject("""
                INSERT INTO work_shifts (shift_code, shift_name, start_time, end_time)
                VALUES (?, ?, TIME '08:00', TIME '17:00') RETURNING shift_id
                """, UUID.class, key(), key());
        for (var employee : List.of(manager, outsider)) {
            jdbc.update("""
                    INSERT INTO attendances (employee_id, shift_id, work_date, status, note)
                    VALUES (?, ?, DATE '2030-12-31', 'COMPLETED', ?)
                    """, employee.id(), shift, "=SUM(1,2)\n\"quoted\"");
            jdbc.update("""
                    INSERT INTO leave_balances (employee_id, leave_type_id, balance_year, allocated_days, used_days, remaining_days)
                    SELECT ?, leave_type_id, 2030, 10, 2, 8 FROM leave_types ORDER BY leave_type_id LIMIT 1
                    """, employee.id());
        }
        jdbc.update("""
                INSERT INTO leave_requests (employee_id, leave_type_id, start_date, end_date, total_days, reason)
                SELECT ?, leave_type_id, DATE '2030-12-31', DATE '2031-01-01', 1, 'Test'
                FROM leave_types ORDER BY leave_type_id LIMIT 1
                """, manager.id());
        String attendance = "/attendance/export?month=2030-12";
        assertThat(client.get(attendance, outsider.token()).getResponse().getStatus()).isEqualTo(403);
        assertThat(client.get(attendance + "&departmentId=" + otherDepartment, manager.token())
                .getResponse().getStatus()).isEqualTo(403);
        var csv = csv(client.get(attendance, manager.token()).getResponse(), "attendance-2030-12.csv");
        assertThat(csv).contains("Mã nhân viên", manager.code(), "\"'=SUM(1,2)\n\"\"quoted\"\"\"")
                .doesNotContain(outsider.code());

        var leaves = csv(client.get("/leaves/export?year=2030&departmentId=" + department, admin).getResponse(),
                "leaves-2030.csv");
        assertThat(leaves).contains("Ngày còn lại", manager.code(), ",10.00,2.00,8.00,1,0,0,0")
                .doesNotContain(outsider.code());
        assertThat(client.get("/attendance/export?month=2030-13", admin).getResponse().getStatus()).isEqualTo(400);
    }

    private static UUID department() throws Exception {
        var code = key();
        return UUID.fromString(result(client.post("/departments", admin,
                Map.of("departmentCode", code, "departmentName", code)).getResponse(), 201)
                .path("departmentId").asText());
    }

    private static TestEmployee employee(UUID department, String role) throws Exception {
        var code = key();
        var email = code + "@hrms.local";
        var payload = new HashMap<String, Object>(Map.of("employeeCode", code, "fullName", "Nguyễn An",
                "email", email, "password", PASSWORD, "hireDate", "2026-01-01"));
        if (department != null) {
            payload.put("departmentId", department);
        }
        var id = UUID.fromString(result(client.post("/employees", admin, payload).getResponse(), 201)
                .path("employeeId").asText());
        if (role != null) {
            jdbc.update("""
                    DELETE FROM employee_roles WHERE employee_id = ?
                    AND role_id = (SELECT role_id FROM roles WHERE role_code = 'EMPLOYEE')
                    """, id);
            jdbc.update("""
                    INSERT INTO employee_roles (employee_id, role_id, assigned_at)
                    SELECT ?, role_id, now() FROM roles WHERE role_code = ?
                    """, id, role);
        }
        var token = client.login(email, PASSWORD);
        assertThat(token).isNotBlank();
        return new TestEmployee(id, code, token);
    }

    private static String key() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static JsonNode result(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        var json = JSON.readTree(response.getContentAsByteArray());
        assertThat(json.path("code").asInt()).isEqualTo(1000);
        return json.path("result");
    }

    private static String csv(MockHttpServletResponse response, String filename) {
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo("text/csv;charset=UTF-8");
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION)).isEqualTo("attachment; filename=\"" + filename + "\"");
        var text = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(text).startsWith("\uFEFF");
        return text;
    }

    private record TestEmployee(UUID id, String code, String token) {
    }
}
