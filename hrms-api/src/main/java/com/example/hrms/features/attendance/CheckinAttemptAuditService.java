package com.example.hrms.features.attendance;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;

/**
 * Persists failed punch attempts on a dedicated raw JDBC connection with
 * auto-commit so the record survives the outer transaction rollback
 * (ERD rule 3: every attempt, success or failure, must be recorded).
 *
 * Why raw JDBC: JdbcTemplate / TransactionTemplate bind to the caller's
 * transaction-bound connection, so the audit insert would be rolled back
 * together with the punch transaction.
 */
@Service
@RequiredArgsConstructor
public class CheckinAttemptAuditService {

    private final DataSource dataSource;

    public void recordFailure(CheckinAttempt a) {
        if (a.getAttemptId() == null)
            a.setAttemptId(UUID.randomUUID());
        String sql = """
                INSERT INTO checkin_attempts
                    (attempt_id, employee_id, attendance_id, device_id, profile_id,
                     location_id, policy_id, punch_type, verification_method,
                     face_match_score, liveness_status, latitude, longitude,
                     gps_accuracy_meters, distance_from_location_meters, gps_status,
                     result_status, failure_reason, attempted_at, client_request_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT (client_request_id) WHERE client_request_id IS NOT NULL DO NOTHING
                """;
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(true);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setObject(1, a.getAttemptId());
                ps.setObject(2, a.getEmployeeId());
                ps.setObject(3, a.getAttendanceId());
                ps.setObject(4, a.getDeviceId());
                ps.setObject(5, a.getProfileId());
                ps.setObject(6, a.getLocationId());
                ps.setObject(7, a.getPolicyId());
                ps.setString(8, a.getPunchType());
                ps.setString(9, a.getVerificationMethod() == null ? "GPS" : a.getVerificationMethod());
                if (a.getFaceMatchScore() != null)
                    ps.setBigDecimal(10, a.getFaceMatchScore());
                else
                    ps.setNull(10, Types.NUMERIC);
                ps.setString(11, a.getLivenessStatus() == null ? "NOT_RUN" : a.getLivenessStatus());
                if (a.getLatitude() != null)
                    ps.setBigDecimal(12, a.getLatitude());
                else
                    ps.setNull(12, Types.NUMERIC);
                if (a.getLongitude() != null)
                    ps.setBigDecimal(13, a.getLongitude());
                else
                    ps.setNull(13, Types.NUMERIC);
                if (a.getGpsAccuracyMeters() != null)
                    ps.setBigDecimal(14, a.getGpsAccuracyMeters());
                else
                    ps.setNull(14, Types.NUMERIC);
                if (a.getDistanceFromLocationMeters() != null)
                    ps.setBigDecimal(15, a.getDistanceFromLocationMeters());
                else
                    ps.setNull(15, Types.NUMERIC);
                ps.setString(16, a.getGpsStatus() == null ? "UNAVAILABLE" : a.getGpsStatus());
                ps.setString(17, a.getResultStatus() == null ? "FAILED" : a.getResultStatus());
                if (a.getFailureReason() != null)
                    ps.setString(18, a.getFailureReason());
                else
                    ps.setNull(18, Types.VARCHAR);
                ps.setTimestamp(19, Timestamp.from(a.getAttemptedAt() == null ? Instant.now() : a.getAttemptedAt()));
                if (a.getClientRequestId() != null)
                    ps.setString(20, a.getClientRequestId());
                else
                    ps.setNull(20, Types.VARCHAR);
                ps.executeUpdate();
            }
        } catch (Exception e) {
            // audit best-effort: log but never mask the business exception
            org.slf4j.LoggerFactory.getLogger(CheckinAttemptAuditService.class)
                    .error("AUDIT-FAIL punch_type={} err={}", a.getPunchType(), e.getMessage());
        }
    }
}
