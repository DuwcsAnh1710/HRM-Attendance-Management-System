package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Biometric M5.1: encryption, consent gate, placeholder face verification. */
class BiometricIntegrationTest extends AbstractIntegrationTest {

        static final String ADMIN_EMAIL = "test-admin@hrms.local";
        static final String ADMIN_PASSWORD = "Admin@12345";
        @Autowired
        WebApplicationContext context;

        static TestClient client;
        static String admin;
        static JdbcTemplate jdbc;

        @BeforeAll
        static void setup(ApplicationContext ctx) throws Exception {
                client = new TestClient((WebApplicationContext) ctx);
                admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
                jdbc = ctx.getBean(JdbcTemplate.class);
        }

        String embeddingB64() {
                byte[] bytes = new byte[256];
                byte[] f = java.nio.ByteBuffer.allocate(4).putFloat(0.5f).array();
                for (int i = 0; i < 64; i++)
                        System.arraycopy(f, 0, bytes, i * 4, 4);
                return Base64.getEncoder().encodeToString(bytes);
        }

        String createEmployee() throws Exception {
                String email = "bio-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local";
                var res = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Bio Test", "email", email,
                                "password", "Password@123", "hireDate", "2026-01-01"));
                return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(res.getResponse().getContentAsString()).path("result").path("employeeId")
                                .asText();
        }

        @Test
        void enroll_withoutConsent_rejected_withConsent_storedEncrypted() throws Exception {
                String empId = createEmployee();
                String email = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(client.get("/employees/" + empId, admin).getResponse().getContentAsString())
                                .path("result").path("email").asText();
                String token = client.login(email, "Password@123");
                String emb = embeddingB64();

                // no consent → 400
                var no = client.post("/biometric/enroll", token, Map.of(
                                "embeddingBase64", emb, "dimension", 64, "modelVersion", "test-v1"));
                assertThat(no.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());

                // record consent → enroll ok
                client.post("/biometric/consent", token, Map.of());
                var ok = client.post("/biometric/enroll", token, Map.of(
                                "embeddingBase64", emb, "dimension", 64, "modelVersion", "test-v1"));
                assertThat(ok.getResponse().getStatus()).isEqualTo(201);

                // ciphertext in DB differs from plaintext
                String ct = jdbc.queryForObject(
                                "SELECT encode(embedding_ciphertext,'base64') FROM employee_biometric_profiles WHERE employee_id=?::uuid",
                                String.class, empId);
                assertThat(ct).isNotEqualTo(emb);
                // 256 plaintext + 12 nonce + 16 GCM tag = 284 (MIME decoder: psql may wrap
                // lines)
                assertThat(Base64.getMimeDecoder().decode(ct).length).isEqualTo(284);
        }

        @Test
        void withdrawConsent_revokesActiveProfile() throws Exception {
                String empId = createEmployee();
                String email = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(client.get("/employees/" + empId, admin).getResponse().getContentAsString())
                                .path("result").path("email").asText();
                String token = client.login(email, "Password@123");

                client.post("/biometric/consent", token, Map.of());
                client.post("/biometric/enroll", token, Map.of(
                                "embeddingBase64", embeddingB64(), "dimension", 64, "modelVersion", "test-v1"));

                var w = client.delete("/biometric/consent", token);
                assertThat(w.getResponse().getStatus()).isEqualTo(200);

                String status = jdbc.queryForObject(
                                "SELECT status FROM employee_biometric_profiles WHERE employee_id=?::uuid ORDER BY enrolled_at DESC LIMIT 1",
                                String.class, empId);
                assertThat(status).isEqualTo("REVOKED");

                // enroll after withdraw → consent required again
                var no = client.post("/biometric/enroll", token, Map.of(
                                "embeddingBase64", embeddingB64(), "dimension", 64, "modelVersion", "test-v1"));
                assertThat(no.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void purge_replacesCiphertextWithTombstone() throws Exception {
                String empId = createEmployee();
                String email = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(client.get("/employees/" + empId, admin).getResponse().getContentAsString())
                                .path("result").path("email").asText();
                String token = client.login(email, "Password@123");

                client.post("/biometric/consent", token, Map.of());
                var enr = client.post("/biometric/enroll", token, Map.of(
                                "embeddingBase64", embeddingB64(), "dimension", 64, "modelVersion", "test-v1"));
                String profileId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(enr.getResponse().getContentAsString()).path("result").path("profileId")
                                .asText();

                client.post("/biometric/profile/" + profileId + "/revoke?reason=t", token, null);
                var purge = client.post("/biometric/profile/" + profileId + "/purge", token, null);
                assertThat(purge.getResponse().getStatus()).isEqualTo(200);

                Map<String, Object> row = jdbc.queryForMap(
                                "SELECT status, length(embedding_ciphertext) AS len FROM employee_biometric_profiles WHERE profile_id=?::uuid",
                                profileId);
                assertThat(row.get("status")).isEqualTo("PURGED");
                assertThat(((Number) row.get("len")).intValue()).isEqualTo(1);
        }

        @Test
        void noToken_returns401() throws Exception {
                assertThat(client.get("/biometric/profile", null).getResponse().getStatus())
                                .isEqualTo(HttpStatus.UNAUTHORIZED.value());
        }
}
