package com.example.hrms.features.hr;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.hr.dto.EmployeeCreationRequest;
import com.example.hrms.features.hr.dto.EmployeeResponse;
import com.example.hrms.features.hr.dto.EmployeeUpdateRequest;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/employees")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EmployeeController {

        EmployeeService employeeService;

        @PostMapping
        @PreAuthorize("hasAuthority('EMPLOYEE_WRITE')")
        @ResponseStatus(HttpStatus.CREATED)
        public ApiResponse<EmployeeResponse> create(@Valid @RequestBody EmployeeCreationRequest request) {
                return ApiResponse.<EmployeeResponse>builder()
                                .result(employeeService.create(request)).build();
        }

        @GetMapping
        @PreAuthorize("hasAuthority('EMPLOYEE_READ')")
        public ApiResponse<Page<EmployeeResponse>> search(
                        @RequestParam(required = false) String keyword,
                        @RequestParam(required = false) String departmentId,
                        @RequestParam(required = false) String status,
                        @PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
                return ApiResponse.<Page<EmployeeResponse>>builder()
                                .result(employeeService.search(keyword, departmentId, status, pageable)).build();
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAuthority('EMPLOYEE_READ')")
        public ApiResponse<EmployeeResponse> get(@PathVariable String id) {
                return ApiResponse.<EmployeeResponse>builder()
                                .result(employeeService.get(id)).build();
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAuthority('EMPLOYEE_WRITE')")
        public ApiResponse<EmployeeResponse> update(@PathVariable String id,
                        @Valid @RequestBody EmployeeUpdateRequest request) {
                return ApiResponse.<EmployeeResponse>builder()
                                .result(employeeService.update(id, request)).build();
        }

        @PatchMapping("/{id}/status")
        @PreAuthorize("hasAuthority('EMPLOYEE_WRITE')")
        public ApiResponse<EmployeeResponse> updateStatus(@PathVariable String id,
                        @RequestParam String status) {
                return ApiResponse.<EmployeeResponse>builder()
                                .result(employeeService.updateStatus(id, status)).build();
        }
}
