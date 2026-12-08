package com.example.hrms.features.attendance;

import com.example.hrms.features.attendance.dto.ManageAttendanceItemResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

@Repository
@RequiredArgsConstructor
public class AttendanceManageRepository {

    private static final String FROM_ATTENDANCE = """
            FROM attendances a
            JOIN employees e ON e.employee_id = a.employee_id
            LEFT JOIN departments d ON d.department_id = e.department_id
            LEFT JOIN work_shifts ws ON ws.shift_id = a.shift_id
            """;

    private static final String ATTENDANCE_COLUMNS = """
            SELECT a.attendance_id::text,
                   a.employee_id::text,
                   e.employee_code,
                   e.full_name,
                   e.department_id::text,
                   d.department_name,
                   a.shift_id::text,
                   ws.shift_code,
                   ws.shift_name,
                   a.work_date,
                   a.first_check_in,
                   a.last_check_out,
                   a.total_work_minutes,
                   a.late_minutes,
                   a.early_leave_minutes,
                   a.status,
                   a.note
            """;

    private final JdbcTemplate jdbcTemplate;

    public Page<ManageAttendanceItemResponse> search(
            LocalDate from,
            LocalDate to,
            UUID departmentId,
            String status,
            String filter,
            String keyword,
            int page,
            int size) {

        StringBuilder where = new StringBuilder(" WHERE a.work_date BETWEEN ? AND ?");
        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        if (departmentId != null) {
            where.append(" AND e.department_id = ?::uuid");
            params.add(departmentId.toString());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND a.status = ?");
            params.add(status.trim());
        }
        if (filter != null && !filter.isBlank()) {
            switch (filter.trim().toUpperCase()) {
                case "LATE" -> where.append(" AND a.late_minutes > 0");
                case "EARLY" -> where.append(" AND a.early_leave_minutes > 0");
                case "MISSING_OUT" -> where.append(" AND a.first_check_in IS NOT NULL AND a.last_check_out IS NULL");
                default -> {
                    // ignore unknown filter token safely
                }
            }
        }
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(e.full_name) LIKE ? OR LOWER(e.employee_code) LIKE ? OR LOWER(e.email) LIKE ?)");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        String fromSql = FROM_ATTENDANCE + where;

        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long totalElements = total == null ? 0L : total;

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 200);
        int offset = safePage * safeSize;

        List<Object> rowParams = new ArrayList<>(params);
        rowParams.add(safeSize);
        rowParams.add(offset);

        String selectSql = ATTENDANCE_COLUMNS + fromSql
                + " ORDER BY a.work_date DESC, e.full_name ASC LIMIT ? OFFSET ?";
        var items = jdbcTemplate.query(selectSql, (rs, idx) -> mapRow(rs), rowParams.toArray());
        return new PageImpl<>(items, PageRequest.of(safePage, safeSize), totalElements);
    }

    public void forEachBetween(LocalDate from, LocalDate to, UUID departmentId,
            Consumer<ManageAttendanceItemResponse> consumer) {
        String sql = ATTENDANCE_COLUMNS + FROM_ATTENDANCE + " WHERE a.work_date BETWEEN ? AND ?"
                + (departmentId == null ? "" : " AND e.department_id = ?")
                + " ORDER BY a.work_date, e.employee_code, a.attendance_id";
        jdbcTemplate.query(connection -> {
            var query = connection.prepareStatement(sql);
            query.setObject(1, from);
            query.setObject(2, to);
            if (departmentId != null) {
                query.setObject(3, departmentId);
            }
            query.setFetchSize(500);
            return query;
        }, rs -> {
            consumer.accept(mapRow(rs));
        });
    }

    private ManageAttendanceItemResponse mapRow(ResultSet rs) throws SQLException {
        Timestamp ci = rs.getTimestamp("first_check_in");
        Timestamp co = rs.getTimestamp("last_check_out");
        Date wd = rs.getDate("work_date");
        return ManageAttendanceItemResponse.builder()
                .attendanceId(rs.getString("attendance_id"))
                .employeeId(rs.getString("employee_id"))
                .employeeCode(rs.getString("employee_code"))
                .employeeName(rs.getString("full_name"))
                .departmentId(rs.getString("department_id"))
                .departmentName(rs.getString("department_name"))
                .shiftId(rs.getString("shift_id"))
                .shiftCode(rs.getString("shift_code"))
                .shiftName(rs.getString("shift_name"))
                .workDate(wd == null ? null : wd.toLocalDate())
                .firstCheckIn(ci == null ? null : ci.toInstant())
                .lastCheckOut(co == null ? null : co.toInstant())
                .totalWorkMinutes(rs.getInt("total_work_minutes"))
                .lateMinutes(rs.getInt("late_minutes"))
                .earlyLeaveMinutes(rs.getInt("early_leave_minutes"))
                .status(rs.getString("status"))
                .note(rs.getString("note"))
                .build();
    }
}
