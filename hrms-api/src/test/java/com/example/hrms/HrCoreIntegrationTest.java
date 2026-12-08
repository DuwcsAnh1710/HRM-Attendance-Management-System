package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.WebApplicationContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

/**
 * HR Core: departments / positions / employees CRUD + validation (mirrors M2).
 */
class HrCoreIntegrationTest extends AbstractIntegrationTest {

        static final String ADMIN_EMAIL = "test-admin@hrms.local";
        static final String ADMIN_PASSWORD = "Admin@12345";

        @Autowired
        WebApplicationContext context;

        static TestClient client;
        static String admin;
        static final JsonMapper JSON = JsonMapper.builder().build();

        @BeforeAll
        static void setup(ApplicationContext ctx) throws Exception {
                client = new TestClient((WebApplicationContext) ctx);
                admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
                assertThat(admin).isNotBlank();
        }

        @Test
        void createDepartment_andDuplicateNameRejected() throws Exception {
                String code = "DEP-" + UUID.randomUUID().toString().substring(0, 8);
                var created = client.post("/departments", admin, Map.of(
                                "departmentCode", code, "departmentName", "Eng-" + code, "description", "test"));
                assertThat(created.getResponse().getStatus()).isEqualTo(201);

                var dup = client.post("/departments", admin, Map.of(
                                "departmentCode", code + "2", "departmentName", "Eng-" + code));
                assertThat(dup.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void departmentPagination_andSearch() throws Exception {
                var res = client.get("/departments?page=0&size=5&keyword=Eng", admin);
                assertThat(res.getResponse().getStatus()).isEqualTo(200);
                assertThat(res.getResponse().getContentAsString()).contains("totalElements");
        }

        @Test
        void employeeSearch_combinesFiltersBeforeSortingAndPaging() throws Exception {
                String key = UUID.randomUUID().toString().substring(0, 8);
                String departmentId = createDepartment("D-" + key);
                String otherDepartmentId = createDepartment("O-" + key);
                String first = createEmployee(key + "-1", "Alpha", departmentId);
                String second = createEmployee(key + "-2", "Zulu", departmentId);
                String onLeave = createEmployee(key + "-3", "Zzz", departmentId);
                createEmployee(key + "-4", "Zzz", otherDepartmentId);
                assertThat(client.patch("/employees/" + onLeave + "/status?status=ON_LEAVE", admin)
                                .getResponse().getStatus()).isEqualTo(200);

                String url = "/employees?keyword=" + key.toUpperCase(java.util.Locale.ROOT) + "&departmentId="
                                + departmentId + "&status=ACTIVE&size=1&sort=fullName,desc";
                var response = client.get(url, admin).getResponse();
                assertThat(response.getStatus()).isEqualTo(200);
                JsonNode page = JSON.readTree(response.getContentAsString()).path("result");
                assertThat(page.path("totalElements").asInt()).isEqualTo(2);
                assertThat(page.path("content").get(0).path("employeeId").asText()).isEqualTo(second);
                assertThat(result(client.get(url + "&page=1", admin).getResponse().getContentAsString())
                                .path("content").get(0).path("employeeId").asText()).isEqualTo(first);
        }

        @Test
        void departmentManager_canBeAssignedReadRetainedAndCleared() throws Exception {
                String key = UUID.randomUUID().toString().substring(0, 8);
                String code = "M-" + key;
                String id = createDepartment(code);
                String managerId = createEmployee(key, "Test Manager", id);
                var request = new HashMap<String, Object>(Map.of("departmentCode", code, "departmentName", code));
                request.put("managerId", managerId);

                var updated = client.put("/departments/" + id, admin, request).getResponse();
                assertThat(updated.getStatus()).isEqualTo(200);
                assertThat(result(updated.getContentAsString()).path("managerName").asText()).isEqualTo("Test Manager");
                var listed = client.get("/departments?keyword=" + code, admin).getResponse();
                assertThat(listed.getStatus()).isEqualTo(200);
                assertThat(result(listed.getContentAsString()).path("content").get(0).path("managerId").asText())
                                .isEqualTo(managerId);

                request.remove("managerId");
                assertThat(client.put("/departments/" + id, admin, request).getResponse().getStatus()).isEqualTo(200);
                assertThat(result(client.get("/departments/" + id, admin).getResponse().getContentAsString())
                                .path("managerId").asText()).isEqualTo(managerId);

                request.put("managerId", null);
                var cleared = client.put("/departments/" + id, admin, request).getResponse();
                assertThat(cleared.getStatus()).isEqualTo(200);
                assertThat(result(cleared.getContentAsString()).path("managerId").isNull()).isTrue();
        }

        @Test
        void corsPreflight_allowsDefaultWebOriginAndRejectsUnknownOrigin() throws Exception {
                var allowed = client.mvc().perform(options("/employees")
                                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                                .andReturn().getResponse();
                assertThat(allowed.getStatus()).isEqualTo(200);
                assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo("http://localhost:5173");
                assertThat(allowed.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS)).contains("Authorization");

                var rejected = client.mvc().perform(options("/employees")
                                .header(HttpHeaders.ORIGIN, "https://unknown.example")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                                .andReturn().getResponse();
                assertThat(rejected.getStatus()).isEqualTo(403);
        }

        @Test
        void createEmployee_duplicateEmailRejected_weakPasswordRejected() throws Exception {
                String email = "emp-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local";
                var created = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Dup Test", "email", email,
                                "password", "Password@123", "hireDate", "2026-01-01"));
                assertThat(created.getResponse().getStatus()).isEqualTo(201);

                var dup = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Dup2", "email", email,
                                "password", "Password@123", "hireDate", "2026-01-01"));
                assertThat(dup.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());

                var weak = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Weak", "email", "w-" + email,
                                "password", "123", "hireDate", "2026-01-01"));
                assertThat(weak.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void updateEmployeeStatus_enumValidated() throws Exception {
                var created = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Status Test", "email",
                                "st-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local",
                                "password", "Password@123", "hireDate", "2026-01-01"));
                String body = created.getResponse().getContentAsString();
                String id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(body).path("result").path("employeeId").asText();

                var ok = client.patch("/employees/" + id + "/status?status=ON_LEAVE", admin);
                assertThat(ok.getResponse().getStatus()).isEqualTo(200);
                assertThat(ok.getResponse().getContentAsString()).contains("ON_LEAVE");

                var bad = client.patch("/employees/" + id + "/status?status=INVALID", admin);
                assertThat(bad.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void noToken_onProtectedEndpoints_returns401() throws Exception {
                assertThat(client.get("/departments", null).getResponse().getStatus())
                                .isEqualTo(HttpStatus.UNAUTHORIZED.value());
                assertThat(client.get("/employees", null).getResponse().getStatus())
                                .isEqualTo(HttpStatus.UNAUTHORIZED.value());
        }

        private String createDepartment(String code) throws Exception {
                var response = client.post("/departments", admin, Map.of("departmentCode", code, "departmentName", code))
                                .getResponse();
                assertThat(response.getStatus()).isEqualTo(201);
                return result(response.getContentAsString()).path("departmentId").asText();
        }

        private String createEmployee(String code, String name, String departmentId) throws Exception {
                var response = client.post("/employees", admin, Map.of(
                                "employeeCode", code, "fullName", name, "departmentId", departmentId,
                                "email", UUID.randomUUID() + "@hrms.local", "password", "Password@123",
                                "hireDate", "2026-01-01")).getResponse();
                assertThat(response.getStatus()).isEqualTo(201);
                return result(response.getContentAsString()).path("employeeId").asText();
        }

        private JsonNode result(String body) throws Exception {
                return JSON.readTree(body).path("result");
        }
}
