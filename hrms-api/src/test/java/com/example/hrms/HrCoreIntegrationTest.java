package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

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
}
