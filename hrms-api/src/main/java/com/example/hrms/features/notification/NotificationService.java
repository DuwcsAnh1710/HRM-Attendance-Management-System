package com.example.hrms.features.notification;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    public record Entry(UUID id, String type, String title, String message, String referenceType, String referenceId,
                        boolean isRead, Instant readAt, Instant createdAt) {}

    public record Inbox(List<Entry> content, long unreadCount, long totalElements, int page, int size) {}

    private record Notice(String type, String title, String message, String referenceType, UUID referenceId) {}
    private record Recipient(UUID id, String email) {}
    private record Counts(long total, long unread) {}

    public void leaveSubmitted(UUID employee, UUID request) {
        notifyApprovers(employee, "LEAVE_APPROVE", new Notice("LEAVE_SUBMITTED", "Đơn nghỉ phép mới",
                "Có đơn nghỉ phép đang chờ bạn duyệt.", "LEAVE_REQUEST", request));
    }

    public void leaveDecided(UUID employee, UUID request, boolean approved) {
        notifyEmployee(employee, new Notice(approved ? "LEAVE_APPROVED" : "LEAVE_REJECTED", "Kết quả đơn nghỉ phép",
                approved ? "Đơn nghỉ phép của bạn đã được duyệt." : "Đơn nghỉ phép của bạn đã bị từ chối.",
                "LEAVE_REQUEST", request));
    }

    public void adjustmentSubmitted(UUID employee, UUID request) {
        notifyApprovers(employee, "ATTENDANCE_ADJUST_APPROVE",
                new Notice("ATTENDANCE_ADJUSTMENT_SUBMITTED", "Yêu cầu điều chỉnh công mới",
                        "Có yêu cầu điều chỉnh công đang chờ bạn duyệt.", "ATTENDANCE_ADJUSTMENT", request));
    }

    public void adjustmentDecided(UUID employee, UUID request, boolean approved) {
        notifyEmployee(employee, new Notice("ATTENDANCE_ADJUSTMENT_DECIDED", "Kết quả điều chỉnh công",
                approved ? "Yêu cầu điều chỉnh công của bạn đã được duyệt."
                        : "Yêu cầu điều chỉnh công của bạn đã bị từ chối.",
                "ATTENDANCE_ADJUSTMENT", request));
    }

    private void notifyApprovers(UUID requester, String permission, Notice notice) {
        var recipients = jdbc.sql("""
                WITH candidates AS (
                    SELECT e.employee_id, e.email,
                           min(CASE WHEN e.employee_id = d.manager_id THEN 0
                                    WHEN r.role_code = 'HR' THEN 1 ELSE 2 END) AS priority
                    FROM employees applicant
                    LEFT JOIN departments d ON d.department_id = applicant.department_id
                    JOIN employees e ON e.employee_id <> applicant.employee_id AND e.status = 'ACTIVE'
                    JOIN employee_roles er ON er.employee_id = e.employee_id
                    JOIN roles r ON r.role_id = er.role_id
                    JOIN role_permissions rp ON rp.role_id = r.role_id
                    JOIN permissions p ON p.permission_id = rp.permission_id
                    WHERE applicant.employee_id = :applicant AND p.permission_code = :permission
                      AND (e.employee_id = d.manager_id OR r.role_code IN ('HR', 'ADMIN'))
                    GROUP BY e.employee_id, e.email
                )
                SELECT employee_id, email FROM candidates
                WHERE priority = (SELECT min(priority) FROM candidates)
                """).param("applicant", requester).param("permission", permission)
                .query((rs, row) -> new Recipient(rs.getObject("employee_id", UUID.class), rs.getString("email")))
                .list();
        recipients.forEach(recipient -> create(recipient, notice));
    }

    private void notifyEmployee(UUID employee, Notice notice) {
        jdbc.sql("SELECT email FROM employees WHERE employee_id = :employee").param("employee", employee)
                .query(String.class).optional().ifPresent(email -> create(new Recipient(employee, email), notice));
    }

    private void create(Recipient recipient, Notice notice) {
        jdbc.sql("""
                INSERT INTO notifications (recipient_employee_id, type, title, message, reference_type, reference_id)
                VALUES (:owner, :type, :title, :message, :referenceType, :referenceId)
                """)
                .param("owner", recipient.id()).param("type", notice.type()).param("title", notice.title())
                .param("message", notice.message()).param("referenceType", notice.referenceType())
                .param("referenceId", notice.referenceId().toString()).update();
        events.publishEvent(new EmailDelivery.Message(recipient.email(), notice.title(), notice.message()));
    }

    @Transactional(readOnly = true)
    public Inbox inbox(UUID employee, boolean unreadOnly, int page, int size) {
        var counts = jdbc.sql("""
                SELECT count(*) AS total, count(*) FILTER (WHERE NOT is_read) AS unread
                FROM notifications WHERE recipient_employee_id = :owner
                """).param("owner", employee)
                .query((rs, row) -> new Counts(rs.getLong("total"), rs.getLong("unread"))).single();
        var content = jdbc.sql("""
                SELECT id, type, title, message, reference_type, reference_id, is_read, read_at, created_at
                FROM notifications WHERE recipient_employee_id = :owner
                """ + (unreadOnly ? " AND NOT is_read" : "") + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset")
                .param("owner", employee).param("limit", size).param("offset", (long) page * size)
                .query((rs, row) -> {
                    OffsetDateTime readAt = rs.getObject("read_at", OffsetDateTime.class);
                    return new Entry(rs.getObject("id", UUID.class), rs.getString("type"), rs.getString("title"),
                            rs.getString("message"), rs.getString("reference_type"), rs.getString("reference_id"),
                            rs.getBoolean("is_read"), readAt == null ? null : readAt.toInstant(),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant());
                }).list();
        return new Inbox(content, counts.unread(), unreadOnly ? counts.unread() : counts.total(), page, size);
    }

    @Transactional
    public void markRead(UUID employee, UUID notification) {
        int matched = jdbc.sql("""
                UPDATE notifications SET is_read = true, read_at = COALESCE(read_at, NOW())
                WHERE id = :id AND recipient_employee_id = :owner
                """).param("id", notification).param("owner", employee).update();
        if (matched == 0) throw new AppException(ErrorCode.NOTIFICATION_NOT_FOUND);
    }

    @Transactional
    public int markAllRead(UUID employee) {
        return jdbc.sql("""
                UPDATE notifications SET is_read = true, read_at = NOW()
                WHERE recipient_employee_id = :owner AND NOT is_read
                """).param("owner", employee).update();
    }
}
