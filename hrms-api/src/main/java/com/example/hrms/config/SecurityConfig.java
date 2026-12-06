package com.example.hrms.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Logout enforcement: decoded tokens whose jti is in invalidated_tokens
     * are rejected at the resource-server level.
     */
    @Bean
    JwtDecoder jwtDecoder(org.springframework.jdbc.core.JdbcTemplate jdbcTemplate) {
        SecretKeySpec secretKey = new SecretKeySpec(signerKey.getBytes(), "HS512");
        JwtDecoder delegate = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS512)
                .build();
        return token -> {
            Jwt jwt = delegate.decode(token);
            String jti = jwt.getId();
            if (jti != null) {
                Boolean revoked = jdbcTemplate.query(
                        "SELECT EXISTS(SELECT 1 FROM invalidated_tokens WHERE id = ?)",
                        rs -> {
                            rs.next();
                            return rs.getBoolean(1);
                        }, jti);
                if (Boolean.TRUE.equals(revoked)) {
                    throw new JwtException("Token has been revoked");
                }
            }
            // tokens issued before the employee's last password change or for non-ACTIVE accounts are rejected
            java.time.Instant issuedAt = jwt.getIssuedAt();
            Object[] row = jdbcTemplate.query(
                    "SELECT status, password_changed_at FROM employees WHERE employee_id::text = ?",
                    rs -> {
                        if (!rs.next()) {
                            return null;
                        }
                        java.sql.Timestamp ts = rs.getTimestamp("password_changed_at");
                        return new Object[] {
                                rs.getString("status"),
                                ts == null ? null : ts.toInstant()
                        };
                    },
                    jwt.getSubject());
            if (row == null || !"ACTIVE".equals(row[0])) {
                throw new JwtException("Employee account is not active");
            }
            java.time.Instant changedAt = (java.time.Instant) row[1];
            if (issuedAt != null && changedAt != null && issuedAt.isBefore(changedAt)) {
                throw new JwtException("Token issued before password change");
            }
            return jwt;
        };
    }

    public final String[] PUBLIC_ENDPOINT = {
            "/auth/log-in", "/auth/introspect"
    };
    @Value("${app.jwt.secret}")
    private String signerKey;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity.authorizeHttpRequests(
                requests -> requests.requestMatchers(HttpMethod.POST, PUBLIC_ENDPOINT).permitAll()
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html")
                        .permitAll()
                        .anyRequest().authenticated());

        httpSecurity.oauth2ResourceServer(oauth2 -> oauth2.jwt(jwtConfigurer -> jwtConfigurer
                .jwtAuthenticationConverter(jwtAuthenticationConverter())));

        httpSecurity.csrf(AbstractHttpConfigurer::disable);

        return httpSecurity.build();
    }

    /**
     * RBAC: the JWT "scope" claim carries permission codes (e.g. EMPLOYEE_READ).
     * They are exposed as plain authorities (no ROLE_ prefix) so that
     * @PreAuthorize("hasAuthority('EMPLOYEE_READ')") works per permission,
     * and hasRole('ADMIN') keeps working against the "roles" claim.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();
        scopeConverter.setAuthoritiesClaimName("scope");
        scopeConverter.setAuthorityPrefix("");

        JwtGrantedAuthoritiesConverter roleConverter = new JwtGrantedAuthoritiesConverter();
        roleConverter.setAuthoritiesClaimName("roles");
        roleConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            var authorities = new java.util.ArrayList<>(scopeConverter.convert(jwt));
            authorities.addAll(roleConverter.convert(jwt));
            return authorities;
        });
        return converter;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
