package com.example.hrms.features.audit;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminAuditLogService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public record Entry(UUID id, UUID actorEmployeeId, String actorEmail, String action, String targetType,
                        String targetId, String summary, JsonNode metadataJson, String ipAddress, Instant createdAt) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String targetType, UUID targetId, String summary, Map<String, ?> metadata) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actor = authentication instanceof JwtAuthenticationToken jwt ? UUID.fromString(jwt.getName()) : null;
        String ip = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request
                ? request.getRequest().getRemoteAddr() : null;
        jdbc.sql("""
                INSERT INTO admin_audit_logs
                    (actor_employee_id, actor_email, action, target_type, target_id, summary, metadata_json, ip_address)
                VALUES (:actor, (SELECT email FROM employees WHERE employee_id = :actor),
                    :action, :type, :id, :summary, CAST(:metadata AS jsonb), :ip)
                """)
                .param("actor", actor).param("action", action).param("type", targetType)
                .param("id", targetId.toString()).param("summary", summary)
                .param("metadata", json.writeValueAsString(metadata)).param("ip", ip)
                .update();
    }

    @Transactional(readOnly = true)
    public Page<Entry> list(String action, UUID actor, String targetType, LocalDate from, LocalDate to,
                            Pageable pageable) {
        if ((from != null && to != null && from.isAfter(to)) || LocalDate.MAX.equals(to)) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        var sql = new StringBuilder(" FROM admin_audit_logs WHERE true");
        Map<String, Object> params = new HashMap<>();
        if (action != null && !action.isBlank()) {
            sql.append(" AND action = :action");
            params.put("action", action.trim().toUpperCase(Locale.ROOT));
        }
        if (actor != null) {
            sql.append(" AND actor_employee_id = :actor");
            params.put("actor", actor);
        }
        if (targetType != null && !targetType.isBlank()) {
            sql.append(" AND target_type = :targetType");
            params.put("targetType", targetType.trim().toUpperCase(Locale.ROOT));
        }
        if (from != null) {
            sql.append(" AND created_at >= :from");
            params.put("from", from.atStartOfDay(BUSINESS_ZONE).toOffsetDateTime());
        }
        if (to != null) {
            sql.append(" AND created_at < :until");
            params.put("until", to.plusDays(1).atStartOfDay(BUSINESS_ZONE).toOffsetDateTime());
        }
        long total = jdbc.sql("SELECT count(*)" + sql).params(params).query(Long.class).single();
        var entries = jdbc.sql("""
                SELECT id, actor_employee_id, actor_email, action, target_type, target_id, summary,
                       metadata_json, ip_address, created_at
                """ + sql + " ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset")
                .params(params).param("size", pageable.getPageSize()).param("offset", pageable.getOffset())
                .query((rs, row) -> {
                    String metadata = rs.getString("metadata_json");
                    return new Entry(rs.getObject("id", UUID.class),
                            rs.getObject("actor_employee_id", UUID.class), rs.getString("actor_email"),
                            rs.getString("action"), rs.getString("target_type"), rs.getString("target_id"),
                            rs.getString("summary"), metadata == null ? null : json.readTree(metadata),
                            rs.getString("ip_address"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
                })
                .list();
        return new PageImpl<>(entries, pageable, total);
    }
}
