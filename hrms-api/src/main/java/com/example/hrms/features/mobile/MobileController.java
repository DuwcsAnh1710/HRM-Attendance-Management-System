package com.example.hrms.features.mobile;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.mobile.dto.MobileBootstrapResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/mobile")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MobileController {

    MobileBootstrapService mobileBootstrapService;

    @GetMapping("/bootstrap")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<MobileBootstrapResponse> bootstrap() {
        UUID employeeId = UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
        return ApiResponse.<MobileBootstrapResponse>builder()
                .result(mobileBootstrapService.bootstrap(employeeId))
                .build();
    }
}
