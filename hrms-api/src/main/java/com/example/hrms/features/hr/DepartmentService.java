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
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DepartmentService {

    DepartmentRepository departmentRepository;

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
        return result.map(this::toResponse);
    }

    public void delete(String id) {
        Department d = departmentRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_FOUND));
        d.setStatus("INACTIVE");
        d.setUpdatedAt(Instant.now());
        departmentRepository.save(d);
    }

    private DepartmentResponse toResponse(Department d) {
        return DepartmentResponse.builder()
                .departmentId(d.getDepartmentId().toString())
                .departmentCode(d.getDepartmentCode())
                .departmentName(d.getDepartmentName())
                .description(d.getDescription())
                .status(d.getStatus())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }
}
