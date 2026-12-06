package com.example.hrms.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Base64;

/**
 * Base for integration tests: boots the full context against a dedicated
 * PostgreSQL test database (hrms_test_db) whose schema is pre-applied via
 * src/test/resources/setup_test_db.sql (mirrors the prod recovery path).
 * Requires a running hrms-postgres container.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret",
                () -> "test-jwt-secret-for-hrms-integration-tests-0123456789abcdef0123456789abcdef");
        registry.add("app.jwt.expiration", () -> "3600000");
        registry.add("app.biometric.encryption-key",
                () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("app.biometric.key-version", () -> "v1");
        registry.add("app.biometric.face-service-url",
                () -> System.getenv().getOrDefault("FACE_SERVICE_URL", ""));
        registry.add("app.biometric.face-service-api-key",
                () -> System.getenv().getOrDefault("FACE_SERVICE_API_KEY", ""));
    }
}
