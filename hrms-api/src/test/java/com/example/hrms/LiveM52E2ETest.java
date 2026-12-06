package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Live M5.2.1 E2E verification: Spring Boot <-> Live Python Face Service (YuNet + SFace) <-> PostgreSQL.
 * Runs only when FACE_SERVICE_URL and FACE_IMAGE_PATH are set in the environment.
 */
@EnabledIfEnvironmentVariable(named = "FACE_SERVICE_URL", matches = "http.*")
class LiveM52E2ETest extends AbstractIntegrationTest {

    static final String ADMIN_EMAIL = "test-admin@hrms.local";
    static final String ADMIN_PASSWORD = "Admin@12345";
    static final JsonMapper JSON = JsonMapper.builder().build();

    static TestClient client;
    static WebApplicationContext wac;
    static JdbcTemplate jdbc;
    static String admin;

    @DynamicPropertySource
    static void faceProps(DynamicPropertyRegistry registry) {
        registry.add("app.biometric.face-service-url", () -> System.getenv("FACE_SERVICE_URL"));
        registry.add("app.biometric.face-service-api-key", () -> System.getenv("FACE_SERVICE_API_KEY"));
    }

    @BeforeAll
    static void setup(ApplicationContext ctx) throws Exception {
        wac = (WebApplicationContext) ctx;
        client = new TestClient(wac);
        jdbc = ctx.getBean(JdbcTemplate.class);
        admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    @AfterAll
    static void restorePolicy() {
        if (jdbc != null) {
            jdbc.update("UPDATE attendance_policies SET require_face = FALSE WHERE policy_code = 'POL_DEFAULT'");
        }
    }

    @Test
    void e2e_enrollImage_verifyCheckin_idempotency_consentWithdraw_andInactive() throws Exception {
        String imgPath = System.getenv("FACE_IMAGE_PATH");
        assertThat(imgPath).isNotBlank();
        byte[] faceBytes = Files.readAllBytes(Path.of(imgPath));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "e2e-" + suffix + "@hrms.local";
        var empRes = client.post("/employees", admin, Map.of(
                "employeeCode", "EMP-" + suffix,
                "fullName", "E2E Face User",
                "email", email,
                "password", "Password@123",
                "hireDate", "2026-01-01"));
        assertThat(empRes.getResponse().getStatus()).isEqualTo(201);
        String empId = JSON.readTree(empRes.getResponse().getContentAsString())
                .path("result").path("employeeId").asText();

        String shiftRes = client.post("/shifts", admin, Map.of(
                "shiftCode", "SH-" + suffix,
                "shiftName", "E2E 0-24 " + suffix,
                "startTime", "00:00:00",
                "endTime", "23:59:00",
                "breakMinutes", 0,
                "lateGraceMinutes", 600,
                "earlyLeaveGraceMinutes", 600,
                "isOvernight", false)).getResponse().getContentAsString();
        String shiftId = JSON.readTree(shiftRes).path("result").path("shiftId").asText();
        client.post("/shift-assignments", admin, Map.of(
                "employeeId", empId,
                "shiftId", shiftId,
                "effectiveFrom", "2026-01-01",
                "daysOfWeek", List.of(1, 2, 3, 4, 5, 6, 7)));

        String token = client.login(email, "Password@123");

        // 1. Bootstrap reports faceServiceAvailable = true
        var cfg = wac.getBean(com.example.hrms.features.biometric.PythonFaceServiceConfig.class);
        var fvs = wac.getBean(com.example.hrms.features.biometric.FaceVerificationService.class);
        var boot = client.get("/mobile/bootstrap", token);
        assertThat(boot.getResponse().getStatus()).isEqualTo(200);
        assertThat(JSON.readTree(boot.getResponse().getContentAsString())
                .path("result").path("biometric").path("faceServiceAvailable").asBoolean())
                .withFailMessage("url=" + cfg.getFaceServiceUrl() + " bean=" + fvs.getClass().getName()
                        + " body=" + boot.getResponse().getContentAsString())
                .isTrue();

        // 2. Record Consent
        assertThat(client.post("/biometric/consent", token, Map.of()).getResponse().getStatus()).isEqualTo(201);

        // 3. Enroll Image via Multipart -> Python YuNet+SFace -> AES-256-GCM -> PostgreSQL
        var mvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
        MockMultipartFile file = new MockMultipartFile("image", "face_a.jpg", MediaType.IMAGE_JPEG_VALUE, faceBytes);
        var enrollRes = mvc.perform(MockMvcRequestBuilders.multipart("/biometric/enroll-image")
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andReturn();
        assertThat(enrollRes.getResponse().getStatus()).isEqualTo(201);

        // 4. Verify AES-256-GCM ciphertext length in DB (128*4 + 12 nonce + 16 tag = 540 bytes)
        String ctB64 = jdbc.queryForObject(
                "SELECT encode(embedding_ciphertext, 'base64') FROM employee_biometric_profiles WHERE employee_id = ?::uuid AND status = 'ACTIVE'",
                String.class, empId);
        assertThat(Base64.getMimeDecoder().decode(ctB64).length).isEqualTo(540);

        // 5. Enable require_face = true and Check-in with faceImageBase64 + HQ GPS
        jdbc.update("UPDATE attendance_policies SET require_face = TRUE WHERE policy_code = 'POL_DEFAULT'");
        String cid = UUID.randomUUID().toString();
        String faceB64 = Base64.getEncoder().encodeToString(faceBytes);
        var punch1 = client.post("/attendance/check-in", token, Map.of(
                "latitude", 10.775900,
                "longitude", 106.701800,
                "gpsAccuracyMeters", 15.0,
                "clientRequestId", cid,
                "faceImageBase64", faceB64,
                "faceImageMimeType", "image/jpeg"));
        assertThat(punch1.getResponse().getStatus())
                .withFailMessage("punch1: " + punch1.getResponse().getContentAsString())
                .isEqualTo(200);
        var punch1Json = JSON.readTree(punch1.getResponse().getContentAsString()).path("result");
        assertThat(punch1Json.path("resultStatus").asText()).isEqualTo("SUCCESS");
        assertThat(punch1Json.path("gpsStatus").asText()).isEqualTo("PASSED");

        // 6. Replay same clientRequestId -> returns identical attemptId
        var punch2 = client.post("/attendance/check-in", token, Map.of(
                "latitude", 10.775900,
                "longitude", 106.701800,
                "gpsAccuracyMeters", 15.0,
                "clientRequestId", cid,
                "faceImageBase64", faceB64,
                "faceImageMimeType", "image/jpeg"));
        assertThat(JSON.readTree(punch2.getResponse().getContentAsString()).path("result").path("attemptId").asText())
                .isEqualTo(punch1Json.path("attemptId").asText());

        // 7. Withdraw Consent -> check-out rejected with BIOMETRIC_CONSENT_REQUIRED (1042)
        assertThat(client.delete("/biometric/consent", token).getResponse().getStatus()).isEqualTo(200);
        Thread.sleep(31_000);
        var punchNoConsent = client.post("/attendance/check-out", token, Map.of(
                "latitude", 10.775900,
                "longitude", 106.701800,
                "gpsAccuracyMeters", 15.0,
                "clientRequestId", UUID.randomUUID().toString(),
                "faceImageBase64", faceB64,
                "faceImageMimeType", "image/jpeg"));
        assertThat(punchNoConsent.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(punchNoConsent.getResponse().getContentAsString()).contains("1042");

        // 8. Deactivate employee -> existing JWT rejected
        assertThat(client.patch("/employees/" + empId + "/status?status=INACTIVE", admin).getResponse().getStatus())
                .isEqualTo(200);
        int deactStatus;
        try {
            deactStatus = client.get("/mobile/bootstrap", token).getResponse().getStatus();
        } catch (org.springframework.security.authentication.AuthenticationServiceException
                | org.springframework.security.oauth2.jwt.JwtException e) {
            deactStatus = HttpStatus.UNAUTHORIZED.value();
        }
        assertThat(deactStatus).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    }
}
