package com.example.hrms.features.report;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.attendance.AttendanceManageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportExportService {

    private final JdbcTemplate jdbc;
    private final AttendanceManageRepository attendanceRepository;

    @Transactional(readOnly = true)
    public byte[] attendance(UUID actorId, String month, UUID requestedDepartment) {
        YearMonth period;
        try {
            if (!month.matches("[0-9]{4}-[0-9]{2}") || month.startsWith("0000")) {
                throw new AppException(ErrorCode.INVALID_REPORT_PERIOD);
            }
            period = YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new AppException(ErrorCode.INVALID_REPORT_PERIOD);
        }
        var department = scopedDepartment(actorId, requestedDepartment);
        var csv = new CsvReport();
        csv.row("Mã nhân viên", "Họ tên", "Phòng ban", "Mã ca", "Ngày công", "Giờ vào (UTC)", "Giờ ra (UTC)",
                "Phút làm việc", "Phút đi muộn", "Phút về sớm", "Trạng thái", "Ghi chú");
        attendanceRepository.forEachBetween(period.atDay(1), period.atEndOfMonth(), department,
                item -> csv.row(item.getEmployeeCode(), item.getEmployeeName(), item.getDepartmentName(),
                        item.getShiftCode(), item.getWorkDate(), item.getFirstCheckIn(), item.getLastCheckOut(),
                        item.getTotalWorkMinutes(), item.getLateMinutes(), item.getEarlyLeaveMinutes(),
                        item.getStatus(), item.getNote()));
        return csv.bytes();
    }

    @Transactional(readOnly = true)
    public byte[] leaves(UUID actorId, int year, UUID requestedDepartment) {
        if (year < 2000 || year > 2200) {
            throw new AppException(ErrorCode.INVALID_REPORT_PERIOD);
        }
        var department = scopedDepartment(actorId, requestedDepartment);
        var csv = new CsvReport();
        csv.row("Năm", "Mã nhân viên", "Họ tên", "Phòng ban", "Mã loại phép", "Loại phép", "Ngày được cấp",
                "Ngày đã dùng", "Ngày còn lại", "Đơn chờ duyệt", "Đơn đã duyệt", "Đơn từ chối", "Đơn đã hủy");
        String sql = """
                WITH balances AS (
                    SELECT employee_id, leave_type_id, allocated_days, used_days, remaining_days
                    FROM leave_balances WHERE balance_year = ?
                ), requests AS (
                    SELECT employee_id, leave_type_id,
                           count(*) FILTER (WHERE status = 'PENDING') AS pending,
                           count(*) FILTER (WHERE status = 'APPROVED') AS approved,
                           count(*) FILTER (WHERE status = 'REJECTED') AS rejected,
                           count(*) FILTER (WHERE status = 'CANCELLED') AS cancelled
                    FROM leave_requests
                    WHERE start_date >= ? AND start_date < ?
                    GROUP BY employee_id, leave_type_id
                )
                SELECT e.employee_code, e.full_name, d.department_name, t.type_code, t.type_name,
                       b.allocated_days, b.used_days, b.remaining_days,
                       coalesce(r.pending, 0), coalesce(r.approved, 0), coalesce(r.rejected, 0), coalesce(r.cancelled, 0)
                FROM balances b FULL JOIN requests r USING (employee_id, leave_type_id)
                JOIN employees e ON e.employee_id = coalesce(b.employee_id, r.employee_id)
                LEFT JOIN departments d ON d.department_id = e.department_id
                JOIN leave_types t ON t.leave_type_id = coalesce(b.leave_type_id, r.leave_type_id)
                """ + (department == null ? "" : " WHERE e.department_id = ?") + " ORDER BY e.employee_code, t.type_code";
        jdbc.query(connection -> {
            var query = connection.prepareStatement(sql);
            query.setInt(1, year);
            query.setObject(2, LocalDate.of(year, 1, 1));
            query.setObject(3, LocalDate.of(year + 1, 1, 1));
            if (department != null) {
                query.setObject(4, department);
            }
            query.setFetchSize(500);
            return query;
        }, row -> {
            csv.row(year, row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getString(5),
                    row.getBigDecimal(6), row.getBigDecimal(7), row.getBigDecimal(8), row.getLong(9),
                    row.getLong(10), row.getLong(11), row.getLong(12));
        });
        return csv.bytes();
    }

    private UUID scopedDepartment(UUID actorId, UUID requested) {
        var scope = jdbc.query("""
                SELECT e.department_id, EXISTS (
                    SELECT 1 FROM employee_roles er JOIN roles r ON r.role_id = er.role_id
                    WHERE er.employee_id = e.employee_id AND r.role_code IN ('ADMIN', 'HR')
                ) AS org_wide
                FROM employees e WHERE e.employee_id = ?
                """, (row, index) -> new ReportScope(row.getObject("department_id", UUID.class),
                        row.getBoolean("org_wide")), actorId)
                .stream().findFirst().orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
        if (scope.orgWide()) {
            return requested;
        }
        if (scope.departmentId() == null || (requested != null && !requested.equals(scope.departmentId()))) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        return scope.departmentId();
    }

    private record ReportScope(UUID departmentId, boolean orgWide) {
    }
}
