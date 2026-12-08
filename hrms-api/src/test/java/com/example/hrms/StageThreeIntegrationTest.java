package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

class StageThreeIntegrationTest extends AbstractIntegrationTest {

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
    void devicesCanBeFilteredLockedUnlockedAndRevokedWithinActorScope() throws Exception {
        var owner = employee();
        var other = employee();
        var hr = employee();
        jdbc.update("""
                DELETE FROM employee_roles
                WHERE employee_id = ? AND role_id = (SELECT role_id FROM roles WHERE role_code = 'EMPLOYEE')
                """, hr.id());
        grantRole(hr.id(), "HR");

        var first = device(owner.id());
        var second = device(owner.id());
        var foreign = device(other.id());
        var path = "/devices/" + first;
        var page = result(client.get("/devices?employeeId=" + owner.id() + "&status=ACTIVE&size=1", admin)
                .getResponse(), 200);
        assertThat(page.path("totalElements").asInt()).isEqualTo(2);
        assertThat(page.path("content")).hasSize(1);
        assertThat(page.path("content").get(0).path("employeeCode").asText()).isEqualTo(owner.code());

        var detail = client.get(path, hr.token()).getResponse();
        assertThat(result(detail, 200).path("employeeName").asText()).isEqualTo("Nguyễn An");
        assertThat(detail.getContentAsString()).doesNotContain("deviceFingerprintHash", "test-device-hash");
        assertThat(client.get(path, owner.token()).getResponse().getStatus()).isEqualTo(403);
        assertThat(changeDeviceStatus(path, "LOCKED", hr.token()).getStatus()).isEqualTo(403);
        grantRole(hr.id(), "EMPLOYEE");
        assertThat(changeDeviceStatus(path, "LOCKED", hr.token()).getStatus()).isEqualTo(403);
        assertThat(client.delete("/devices/" + foreign, owner.token()).getResponse().getStatus()).isEqualTo(404);
        assertThat(result(client.delete("/devices/" + second, owner.token()).getResponse(), 200)
                .path("status").asText()).isEqualTo("REVOKED");

        assertThat(result(changeDeviceStatus(path, "LOCKED", admin), 200).path("status").asText()).isEqualTo("LOCKED");
        assertThat(changeDeviceStatus(path, "ACTIVE", owner.token()).getStatus()).isEqualTo(403);
        assertThat(result(client.get("/devices?employeeId=" + owner.id() + "&status=LOCKED", admin)
                .getResponse(), 200).path("totalElements").asInt()).isEqualTo(1);
        assertThat(result(changeDeviceStatus(path, "ACTIVE", admin), 200).path("status").asText()).isEqualTo("ACTIVE");
        assertThat(result(client.delete(path, admin).getResponse(), 200).path("status").asText()).isEqualTo("REVOKED");
        assertThat(result(client.delete(path, admin).getResponse(), 200).path("status").asText()).isEqualTo("REVOKED");
        assertThat(changeDeviceStatus(path, "ACTIVE", admin).getStatus()).isEqualTo(409);
        assertThat(changeDeviceStatus(path, "BROKEN", admin).getStatus()).isEqualTo(400);
        assertThat(client.get("/devices?status=BROKEN", admin).getResponse().getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT status FROM registered_devices WHERE device_id = ?", String.class, first))
                .isEqualTo("REVOKED");
    }

    @Test
    void replacesPermissionsByCodeOrIdAndEnforcesChangesForAnExistingToken() throws Exception {
        var employee = employee();
        var roleId = UUID.randomUUID();
        var roleCode = "TEST_" + key();
        jdbc.update("INSERT INTO roles (role_id, role_code, role_name) VALUES (?, ?, ?)", roleId, roleCode, roleCode);
        grantRole(employee.id(), roleCode);
        var path = "/roles/" + roleId + "/permissions";

        assertThat(client.get("/departments", employee.token()).getResponse().getStatus()).isEqualTo(403);
        assertThat(client.put(path, employee.token(), Map.of("permissionCodes", List.of("DEPARTMENT_READ")))
                .getResponse().getStatus()).isEqualTo(403);

        var updated = result(client.put(path, admin,
                Map.of("permissionCodes", List.of(" department_read ", "DEPARTMENT_READ"))).getResponse(), 200);
        assertThat(updated.path("roleCode").asText()).isEqualTo(roleCode);
        assertThat(updated.path("permissions").toString()).isEqualTo("[\"DEPARTMENT_READ\"]");
        assertThat(client.get("/departments", employee.token()).getResponse().getStatus()).isEqualTo(200);

        UUID positionRead = jdbc.queryForObject("SELECT permission_id FROM permissions WHERE permission_code = 'POSITION_READ'",
                UUID.class);
        assertThat(client.put(path, admin, Map.of("permissionIds", List.of(positionRead, UUID.randomUUID())))
                .getResponse().getStatus()).isEqualTo(400);
        assertThat(client.put(path, admin, Map.of("permissionIds", List.of(), "permissionCodes", List.of()))
                .getResponse().getStatus()).isEqualTo(400);
        assertThat(client.get("/departments", employee.token()).getResponse().getStatus()).isEqualTo(200);
        assertThat(client.get("/positions", employee.token()).getResponse().getStatus()).isEqualTo(403);

        assertThat(result(client.put(path, admin, Map.of("permissionIds", List.of(positionRead))).getResponse(), 200)
                .path("permissions").toString()).isEqualTo("[\"POSITION_READ\"]");
        assertThat(client.get("/departments", employee.token()).getResponse().getStatus()).isEqualTo(403);
        assertThat(client.get("/positions", employee.token()).getResponse().getStatus()).isEqualTo(200);

        assertThat(result(client.put(path, admin, Map.of("permissionCodes", List.of())).getResponse(), 200)
                .path("permissions")).isEmpty();
        assertThat(client.get("/positions", employee.token()).getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void adminRoleCannotLoseItsManagementPermission() throws Exception {
        UUID roleId = jdbc.queryForObject("SELECT role_id FROM roles WHERE role_code = 'ADMIN'", UUID.class);
        var path = "/roles/" + roleId + "/permissions";
        var removeManagement = client.put(path, admin, Map.of("permissionCodes", List.of("DEVICE_READ"))).getResponse();
        assertThat(removeManagement.getStatus()).isEqualTo(400);
        assertThat(JSON.readTree(removeManagement.getContentAsByteArray()).path("code").asInt()).isEqualTo(1089);
        assertThat(client.put(path, admin, Map.of("permissionIds", List.of())).getResponse().getStatus()).isEqualTo(400);
        assertThat(client.get("/rbac/roles", admin).getResponse().getStatus()).isEqualTo(200);
        assertThat(client.get("/departments", admin).getResponse().getStatus()).isEqualTo(200);
    }

    private static MockHttpServletResponse changeDeviceStatus(String path, String status, String token) throws Exception {
        return client.mvc().perform(patch(path + "/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("status", status))))
                .andReturn().getResponse();
    }

    private static UUID device(UUID owner) {
        return jdbc.queryForObject("""
                INSERT INTO registered_devices (employee_id, device_name, device_type, device_fingerprint_hash)
                VALUES (?, 'Test mobile', 'MOBILE', 'test-device-hash') RETURNING device_id
                """, UUID.class, owner);
    }

    private static void grantRole(UUID employeeId, String code) {
        jdbc.update("""
                INSERT INTO employee_roles (employee_id, role_id, assigned_at)
                SELECT ?, role_id, now() FROM roles WHERE role_code = ?
                """, employeeId, code);
    }

    private static TestEmployee employee() throws Exception {
        var code = key();
        var email = code + "@hrms.local";
        var created = result(client.post("/employees", admin, Map.of(
                "employeeCode", code, "fullName", "Nguyễn An", "email", email, "password", PASSWORD,
                "hireDate", "2026-01-01")).getResponse(), 201);
        var token = client.login(email, PASSWORD);
        assertThat(token).isNotBlank();
        return new TestEmployee(UUID.fromString(created.path("employeeId").asText()), code, token);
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

    private record TestEmployee(UUID id, String code, String token) {
    }
}
