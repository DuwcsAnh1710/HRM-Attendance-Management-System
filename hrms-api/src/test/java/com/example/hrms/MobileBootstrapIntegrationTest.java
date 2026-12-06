package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.WebApplicationContext;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Phase 1 Backend Prep: /mobile/bootstrap, JWT expiration unit fix, and ACTIVE status enforcement. */
class MobileBootstrapIntegrationTest extends AbstractIntegrationTest {

    static final String ADMIN_EMAIL = "test-admin@hrms.local";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final JsonMapper JSON = JsonMapper.builder().build();

    static TestClient client;
    static String admin;

    @BeforeAll
    static void setup(ApplicationContext ctx) throws Exception {
        client = new TestClient((WebApplicationContext) ctx);
        admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    @Test
    void bootstrap_withoutToken_returns401() throws Exception {
        var res = client.get("/mobile/bootstrap", null);
        assertThat(res.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    }

    @Test
    void bootstrap_activeEmployee_returnsAggregatedContext() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "mob-" + suffix + "@hrms.local";
        var empRes = client.post("/employees", admin, Map.of(
                "employeeCode", "EMP-" + suffix,
                "fullName", "Mobile User",
                "email", email,
                "password", "Password@123",
                "hireDate", "2026-01-01"));
        assertThat(empRes.getResponse().getStatus()).isEqualTo(201);

        String token = client.login(email, "Password@123");
        var res = client.get("/mobile/bootstrap", token);
        assertThat(res.getResponse().getStatus()).isEqualTo(200);

        var result = JSON.readTree(res.getResponse().getContentAsString()).path("result");
        assertThat(result.path("employee").path("email").asText()).isEqualTo(email);
        assertThat(result.path("employee").path("status").asText()).isEqualTo("ACTIVE");
        assertThat(result.path("eligibility").path("attendanceEligible").asBoolean()).isTrue();
        assertThat(result.path("eligibility").path("reason").asText()).isEqualTo("REQUIRED");
        assertThat(result.path("policy").path("policyCode").asText()).isEqualTo("POL_DEFAULT");
        assertThat(result.path("policy").path("locations")).isNotEmpty();
        assertThat(result.path("biometric").path("consentRecorded").asBoolean()).isFalse();
        assertThat(result.path("biometric").path("profileStatus").asText()).isEqualTo("NONE");
        assertThat(result.path("biometric").path("faceServiceAvailable").asBoolean()).isFalse();
        assertThat(result.path("features").path("canCheckIn").asBoolean()).isTrue();
        assertThat(result.path("features").path("canRequestLeave").asBoolean()).isTrue();
    }

    @Test
    void deactivatedEmployee_existingJwtRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "deact-" + suffix + "@hrms.local";
        var empRes = client.post("/employees", admin, Map.of(
                "employeeCode", "EMP-" + suffix,
                "fullName", "Deactivated User",
                "email", email,
                "password", "Password@123",
                "hireDate", "2026-01-01"));
        assertThat(empRes.getResponse().getStatus()).isEqualTo(201);
        String empId = JSON.readTree(empRes.getResponse().getContentAsString())
                .path("result").path("employeeId").asText();

        String token = client.login(email, "Password@123");
        assertThat(client.get("/mobile/bootstrap", token).getResponse().getStatus()).isEqualTo(200);

        var deactivate = client.patch("/employees/" + empId + "/status?status=INACTIVE", admin);
        assertThat(deactivate.getResponse().getStatus()).isEqualTo(200);

        // existing JWT must now be rejected at jwtDecoder
        for (String path : new String[] { "/mobile/bootstrap", "/attendance/status" }) {
            int status;
            try {
                status = client.get(path, token).getResponse().getStatus();
            } catch (org.springframework.security.authentication.AuthenticationServiceException
                    | org.springframework.security.oauth2.jwt.JwtException e) {
                // MockMvc may surface decoder exceptions thrown inside the filter chain;
                // in production these map to 401 via the resource server.
                status = HttpStatus.UNAUTHORIZED.value();
            }
            assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        }
    }

    @Test
    void login_jwtExpiration_matchesConfiguredMilliseconds() throws Exception {
        String[] parts = admin.split("\\.");
        assertThat(parts).hasSize(3);
        String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]));
        var payload = JSON.readTree(payloadJson);
        long iat = payload.path("iat").asLong();
        long exp = payload.path("exp").asLong();
        // application-test.properties sets app.jwt.expiration=3600000 ms (3600 seconds)
        assertThat(exp - iat).isEqualTo(3600L);
    }
}
