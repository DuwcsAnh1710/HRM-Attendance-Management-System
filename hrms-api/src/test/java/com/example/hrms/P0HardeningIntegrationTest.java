package com.example.hrms;

import com.example.hrms.config.SecurityCacheService;
import com.example.hrms.config.TokenCleanupScheduler;
import com.example.hrms.features.auth.InvalidatedToken;
import com.example.hrms.features.auth.InvalidatedTokenRepository;
import com.example.hrms.features.auth.LoginRateLimiter;
import com.example.hrms.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class P0HardeningIntegrationTest extends AbstractIntegrationTest {

    private static MockMvc mvc;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    SecurityCacheService securityCacheService;

    @Autowired
    InvalidatedTokenRepository invalidatedTokenRepository;

    @Autowired
    TokenCleanupScheduler tokenCleanupScheduler;

    @Autowired
    LoginRateLimiter loginRateLimiter;

    @BeforeAll
    static void setup(ApplicationContext context) {
        mvc = MockMvcBuilders
                .webAppContextSetup((WebApplicationContext) context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void actuatorHealth_isPubliclyAccessibleAndUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void swaggerDocs_areBlockedWhenDisabledByDefault() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_evictsAndBlocksCachedTokenImmediately() throws Exception {
        String token = loginAndGetToken("test-admin@hrms.local", "Admin@12345");

        // Warm up SecurityCacheService caches with an authenticated request
        mvc.perform(get("/auth/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Logout must immediately mark token invalidated in cache + DB
        mvc.perform(post("/auth/log-out")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mvc.perform(get("/auth/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginEndpoint_returns429WhenRateLimitExceeded() throws Exception {
        // Temporarily set maxAttempts=2 on the singleton limiter for a deterministic 429 check
        Object originalMax = ReflectionTestUtils.getField(loginRateLimiter, "maxAttempts");
        ReflectionTestUtils.setField(loginRateLimiter, "maxAttempts", 2);
        try {
            String ip = "198.51.100." + UUID.randomUUID().toString().substring(0, 2).hashCode();
            String payload = "{\"username\":\"ratelimit-test@hrms.local\",\"password\":\"WrongPass1!\"}";

            for (int i = 0; i < 2; i++) {
                mvc.perform(post("/auth/log-in")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                        .andExpect(status().isUnauthorized());
            }

            mvc.perform(post("/auth/log-in")
                    .header("X-Forwarded-For", ip)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
                    .andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value(1096));
        } finally {
            ReflectionTestUtils.setField(loginRateLimiter, "maxAttempts", originalMax);
        }
    }

    @Test
    void tokenCleanupScheduler_deletesOnlyExpiredTokens() {
        String expiredId = "expired-" + UUID.randomUUID();
        String activeId = "active-" + UUID.randomUUID();
        invalidatedTokenRepository.save(InvalidatedToken.builder()
                .id(expiredId)
                .expiryTime(Instant.now().minusSeconds(60))
                .build());
        invalidatedTokenRepository.save(InvalidatedToken.builder()
                .id(activeId)
                .expiryTime(Instant.now().plusSeconds(3600))
                .build());

        int purged = tokenCleanupScheduler.purgeExpiredTokens();
        assertTrue(purged >= 1);
        assertFalse(invalidatedTokenRepository.existsById(expiredId));
        assertTrue(invalidatedTokenRepository.existsById(activeId));
        invalidatedTokenRepository.deleteById(activeId);
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        String body = MAPPER.writeValueAsString(
                java.util.Map.of("username", username, "password", password));
        String resp = mvc.perform(post("/auth/log-in")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode root = MAPPER.readTree(resp);
        return root.path("result").path("token").asText();
    }
}
