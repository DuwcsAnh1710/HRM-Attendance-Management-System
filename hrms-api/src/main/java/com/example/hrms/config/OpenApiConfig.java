package com.example.hrms.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger/OpenAPI: bearer JWT security scheme so protected endpoints can be
 * tested from the UI (click Authorize, paste the token from /auth/log-in).
 *
 * Prod guard: springdoc endpoints are disabled entirely when
 * springdoc.api-docs.enabled=false (set in prod profile) — the SecurityConfig
 * permitAll on swagger paths then has nothing to expose.
 */
@Configuration
public class OpenApiConfig {

        private static final String SECURITY_SCHEME_NAME = "bearerAuth";

        @Value("${springdoc.api-docs.enabled:true}")
        boolean apiDocsEnabled;

        @Bean
        public OpenAPI hrmsOpenApi(@Value("${server.servlet.context-path:/api}") String contextPath) {
                return new OpenAPI()
                                .info(new Info()
                                                .title("HRMS API")
                                                .description("""
                                                                Human Resource Management System backend (ERD 3.0, 27 tables).

                                                                Modules: Authentication & RBAC, HR Core, Shift Management,
                                                                Attendance (GPS), Biometric (1:1 face, encrypted embeddings),
                                                                Leave Management, Dashboards.

                                                                Timezone: timestamps are stored in UTC; business day/shift
                                                                evaluation uses Asia/Ho_Chi_Minh.
                                                                """)
                                                .version("3.0")
                                                .contact(new Contact().name("HRMS Team")))
                                .servers(List.of(new Server().url(contextPath).description("Local API")))
                                .components(new Components()
                                                .addSecuritySchemes(SECURITY_SCHEME_NAME,
                                                                new SecurityScheme()
                                                                                .type(SecurityScheme.Type.HTTP)
                                                                                .scheme("bearer")
                                                                                .bearerFormat("JWT")))
                                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
        }

        @Bean
        public GroupedOpenApi authGroup() {
                return GroupedOpenApi.builder().group("01 - Authentication & RBAC")
                                .pathsToMatch("/auth/**", "/admin/audit-logs").build();
        }

        @Bean
        public GroupedOpenApi hrCoreGroup() {
                return GroupedOpenApi.builder().group("02 - HR Core")
                                .pathsToMatch("/departments/**", "/positions/**", "/employees/**").build();
        }

        @Bean
        public GroupedOpenApi shiftGroup() {
                return GroupedOpenApi.builder().group("03 - Shift Management")
                                .pathsToMatch("/shifts/**", "/shift-assignments/**", "/shift-schedule").build();
        }

        @Bean
        public GroupedOpenApi attendanceGroup() {
                return GroupedOpenApi.builder().group("04 - Attendance")
                                .pathsToMatch("/attendance/**", "/me/schedule").build();
        }

        @Bean
        public GroupedOpenApi biometricGroup() {
                return GroupedOpenApi.builder().group("05 - Biometric")
                                .pathsToMatch("/biometric/**").build();
        }

        @Bean
        public GroupedOpenApi leaveGroup() {
                return GroupedOpenApi.builder().group("06 - Leave")
                                .pathsToMatch("/leave-**").build();
        }

        @Bean
        public GroupedOpenApi dashboardGroup() {
                return GroupedOpenApi.builder().group("07 - Dashboards")
                                .pathsToMatch("/dashboards/**").build();
        }

        @Bean
        public GroupedOpenApi mobileGroup() {
                return GroupedOpenApi.builder().group("08 - Mobile")
                                .pathsToMatch("/mobile/**").build();
        }
}
