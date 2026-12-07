package com.example.hrms.features.hr;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.hr.dto.DepartmentRequest;
import com.example.hrms.features.hr.dto.DepartmentResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DepartmentService {

    DepartmentRepository departmentRepository;
    JdbcTemplate jdbcTemplate;

    public DepartmentResponse create(DepartmentRequest request) {
        if (departmentRepository.existsByDepartmentName(request.getDepartmentName()))
            throw new AppException(ErrorCode.DEPARTMENT_EXISTED);
        Department d = Department.builder()
                .departmentId(UUID.randomUUID())
                .departmentCode(request.getDepartmentCode())
                .departmentName(request.getDepartmentName())
                .description(request.getDescription())
                .status("ACTIVE")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        d = departmentRepository.save(d);
        return toResponse(d);
    }

    public DepartmentResponse update(String id, DepartmentRequest request) {
        Department d = departmentRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_FOUND));
        d.setDepartmentName(request.getDepartmentName());
        d.setDescription(request.getDescription());
        d.setUpdatedAt(Instant.now());
        return toResponse(departmentRepository.save(d));
    }

    public DepartmentResponse get(String id) {
        return toResponse(departmentRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_FOUND)));
    }

    public Page<DepartmentResponse> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("departmentName").ascending());
        Page<Department> result;
        if (keyword == null || keyword.isBlank()) {
            result = departmentRepository.findAll(pageable);
        } else {
            result = departmentRepository.findByDepartmentNameContainingIgnoreCase(keyword, pageable);
        }
        Map<UUID, Long> counts = activeCountsByDepartment();
        return result.map(d -> toResponse(d, counts.getOrDefault(d.getDepartmentId(), 0L)));
    }

    public void delete(String id) {
        Department d = departmentRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_FOUND));
        d.setStatus("INACTIVE");
        d.setUpdatedAt(Instant.now());
        departmentRepository.save(d);
    }

    private Map<UUID, Long> activeCountsByDepartment() {
        Map<UUID, Long> counts = new HashMap<>();
        jdbcTemplate.query(
                "SELECT department_id::text, COUNT(*) FROM employees WHERE department_id IS NOT NULL AND status = 'ACTIVE' GROUP BY department_id",
                rs -> {
                    counts.put(UUID.fromString(rs.getString(1)), rs.getLong(2));
                });
        return counts;
    }

    private DepartmentResponse toResponse(Department d) {
        Long cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE department_id = ?::uuid AND status = 'ACTIVE'",
                Long.class, d.getDepartmentId().toString());
        return toResponse(d, cnt == null ? 0L : cnt);
    }

    private DepartmentResponse toResponse(Department d, Long activeCount) {
        return DepartmentResponse.builder()
                .departmentId(d.getDepartmentId().toString())
                .departmentCode(d.getDepartmentCode())
                .departmentName(d.getDepartmentName())
                .description(d.getDescription())
                .status(d.getStatus())
                .activeEmployeeCount(activeCount)
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }
}
