package com.example.hrms.features.dashboard;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * SQL-level aggregation for dashboards — no full-table loads in Java.
 * JdbcTemplate-based: keeps aggregation in PostgreSQL.
 */
@Repository
@RequiredArgsConstructor
public class DashboardRepository {

    private final JdbcTemplate jdbcTemplate;

    /** attendance summary per status for a date range: [status, count] */
    public List<Object[]> attendanceStatusCounts(LocalDate from, LocalDate to) {
        return attendanceStatusCounts(from, to, null);
    }

    public List<Object[]> attendanceStatusCounts(LocalDate from, LocalDate to, UUID departmentId) {
        if (departmentId == null) {
            return jdbcTemplate.query(
                    "SELECT status, COUNT(*) FROM attendances WHERE work_date BETWEEN ? AND ? GROUP BY status",
                    (rs, i) -> new Object[] { rs.getString(1), rs.getLong(2) }, from, to);
        }
        return jdbcTemplate.query("""
                SELECT a.status, COUNT(*)
                FROM attendances a
                JOIN employees e ON e.employee_id = a.employee_id
                WHERE a.work_date BETWEEN ? AND ? AND e.department_id = ?::uuid
                GROUP BY a.status
                """, (rs, i) -> new Object[] { rs.getString(1), rs.getLong(2) }, from, to, departmentId.toString());
    }

    /** daily check-in and late series: [work_date, checked_in_count, late_count] */
    public List<Object[]> dailyAttendanceSeries(LocalDate from, LocalDate to, UUID departmentId) {
        if (departmentId == null) {
            return jdbcTemplate.query("""
                    SELECT a.work_date,
                           COUNT(*) FILTER (WHERE a.first_check_in IS NOT NULL) AS checked_in_count,
                           COUNT(*) FILTER (WHERE a.late_minutes > 0) AS late_count
                    FROM attendances a
                    WHERE a.work_date BETWEEN ? AND ?
                    GROUP BY a.work_date
                    ORDER BY a.work_date ASC
                    """, (rs, i) -> new Object[] {
                        rs.getDate(1).toLocalDate(), rs.getLong(2), rs.getLong(3)
                    }, from, to);
        }
        return jdbcTemplate.query("""
                SELECT a.work_date,
                       COUNT(*) FILTER (WHERE a.first_check_in IS NOT NULL) AS checked_in_count,
                       COUNT(*) FILTER (WHERE a.late_minutes > 0) AS late_count
                FROM attendances a
                JOIN employees e ON e.employee_id = a.employee_id
                WHERE a.work_date BETWEEN ? AND ? AND e.department_id = ?::uuid
                GROUP BY a.work_date
                ORDER BY a.work_date ASC
                """, (rs, i) -> new Object[] {
                    rs.getDate(1).toLocalDate(), rs.getLong(2), rs.getLong(3)
                }, from, to, departmentId.toString());
    }

    /**
     * late/absent stats for one employee: [total, late_count, absent_count,
     * total_work_minutes]
     */
    public List<Object[]> employeeAttendanceStats(UUID employeeId, LocalDate from, LocalDate to) {
        return jdbcTemplate.query("""
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN late_minutes > 0 THEN 1 ELSE 0 END), 0) AS late_count,
                       COALESCE(SUM(CASE WHEN status = 'ABSENT' THEN 1 ELSE 0 END), 0) AS absent_count,
                       COALESCE(SUM(total_work_minutes), 0) AS total_work_minutes
                FROM attendances
                WHERE employee_id = ?::uuid AND work_date BETWEEN ? AND ?
                """, (rs, i) -> new Object[] { rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4) },
                employeeId.toString(), from, to);
    }

    /** department headcount (active employees): [department_name, count] */
    public List<Object[]> departmentHeadcounts() {
        return jdbcTemplate.query("""
                SELECT d.department_name, COUNT(e.employee_id)
                FROM departments d
                LEFT JOIN employees e ON e.department_id = d.department_id AND e.status = 'ACTIVE'
                GROUP BY d.department_name ORDER BY d.department_name
                """, (rs, i) -> new Object[] { rs.getString(1), rs.getLong(2) });
    }

    public long pendingLeaveCount() {
        return pendingLeaveCount(null);
    }

    public long pendingLeaveCount(UUID departmentId) {
        Long n = departmentId == null
                ? jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM leave_requests WHERE status = 'PENDING'", Long.class)
                : jdbcTemplate.queryForObject("""
                        SELECT COUNT(*)
                        FROM leave_requests lr
                        JOIN employees e ON e.employee_id = lr.employee_id
                        WHERE lr.status = 'PENDING' AND e.department_id = ?::uuid
                        """, Long.class, departmentId.toString());
        return n == null ? 0 : n;
    }

    public long pendingAdjustmentCount() {
        return pendingAdjustmentCount(null);
    }

    public long pendingAdjustmentCount(UUID departmentId) {
        Long n = departmentId == null
                ? jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM attendance_adjustments WHERE status = 'PENDING'", Long.class)
                : jdbcTemplate.queryForObject("""
                        SELECT COUNT(*)
                        FROM attendance_adjustments aa
                        JOIN employees e ON e.employee_id = aa.employee_id
                        WHERE aa.status = 'PENDING' AND e.department_id = ?::uuid
                        """, Long.class, departmentId.toString());
        return n == null ? 0 : n;
    }

    /** late arrivals top list: [employee_code, full_name, late_days] */
    public List<Object[]> lateArrivalsTop(LocalDate from, LocalDate to, int limit) {
        return lateArrivalsTop(from, to, limit, null);
    }

    public List<Object[]> lateArrivalsTop(LocalDate from, LocalDate to, int limit, UUID departmentId) {
        if (departmentId == null) {
            return jdbcTemplate.query("""
                    SELECT e.employee_code, e.full_name, COUNT(*) AS late_days
                    FROM attendances a JOIN employees e ON e.employee_id = a.employee_id
                    WHERE a.late_minutes > 0 AND a.work_date BETWEEN ? AND ?
                    GROUP BY e.employee_code, e.full_name
                    ORDER BY late_days DESC LIMIT ?
                    """, (rs, i) -> new Object[] { rs.getString(1), rs.getString(2), rs.getLong(3) },
                    from, to, limit);
        }
        return jdbcTemplate.query("""
                SELECT e.employee_code, e.full_name, COUNT(*) AS late_days
                FROM attendances a JOIN employees e ON e.employee_id = a.employee_id
                WHERE a.late_minutes > 0 AND a.work_date BETWEEN ? AND ? AND e.department_id = ?::uuid
                GROUP BY e.employee_code, e.full_name
                ORDER BY late_days DESC LIMIT ?
                """, (rs, i) -> new Object[] { rs.getString(1), rs.getString(2), rs.getLong(3) },
                from, to, departmentId.toString(), limit);
    }
}
