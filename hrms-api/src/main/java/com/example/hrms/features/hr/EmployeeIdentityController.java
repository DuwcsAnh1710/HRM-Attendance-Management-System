package com.example.hrms.features.hr;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.hr.dto.EmployeeResponse;
import com.example.hrms.features.hr.dto.NfcIdentityUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/me/identity")
@RequiredArgsConstructor
public class EmployeeIdentityController {

    private final EmployeeService employeeService;

    @PostMapping("/nfc")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EmployeeResponse> updateFromNfc(Principal principal,
            @Valid @RequestBody NfcIdentityUpdateRequest request) {
        return ApiResponse.<EmployeeResponse>builder()
                .result(employeeService.updateIdentityFromNfc(UUID.fromString(principal.getName()), request))
                .build();
    }
}
