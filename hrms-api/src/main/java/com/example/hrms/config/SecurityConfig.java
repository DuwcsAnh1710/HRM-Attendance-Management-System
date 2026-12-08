package com.example.hrms.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.spec.SecretKeySpec;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Logout enforcement: decoded tokens whose jti is in invalidated_tokens
     * are rejected at the resource-server level.
     */
    @Bean
    JwtDecoder jwtDecoder(JdbcTemplate jdbcTemplate) {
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
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigurationSource,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        httpSecurity.cors(cors -> cors.configurationSource(corsConfigurationSource));
        httpSecurity.authorizeHttpRequests(
                requests -> requests.requestMatchers(HttpMethod.POST, PUBLIC_ENDPOINT).permitAll()
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html")
                        .permitAll()
                        .anyRequest().authenticated());

        httpSecurity.oauth2ResourceServer(oauth2 -> oauth2.jwt(jwtConfigurer -> jwtConfigurer
                .jwtAuthenticationConverter(jwtAuthenticationConverter)));

        httpSecurity.csrf(AbstractHttpConfigurer::disable);

        return httpSecurity.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of("Content-Disposition"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter(JdbcTemplate jdbcTemplate) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        // Resolve current grants for the signed employee ID so role changes apply to issued tokens.
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Set<GrantedAuthority> authorities = new LinkedHashSet<>();
            jdbcTemplate.query("""
                    SELECT r.role_code, p.permission_code
                    FROM employee_roles er
                    JOIN roles r ON r.role_id = er.role_id
                    LEFT JOIN role_permissions rp ON rp.role_id = r.role_id
                    LEFT JOIN permissions p ON p.permission_id = rp.permission_id
                    WHERE er.employee_id = ?
                    """, row -> {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + row.getString("role_code")));
                String code = row.getString("permission_code");
                if (code != null) {
                    authorities.add(new SimpleGrantedAuthority(code));
                }
            }, UUID.fromString(jwt.getSubject()));
            return authorities;
        });
        return converter;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
