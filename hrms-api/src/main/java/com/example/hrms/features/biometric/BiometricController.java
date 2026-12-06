package com.example.hrms.features.biometric;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.biometric.dto.ConsentRequest;
import com.example.hrms.features.biometric.dto.ConsentResponse;
import com.example.hrms.features.biometric.dto.EnrollmentRequest;
import com.example.hrms.features.biometric.dto.EnrollmentResponse;
import com.example.hrms.features.biometric.dto.ProfileResponse;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BiometricController {

    BiometricService biometricService;

    private UUID me() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    // ---------------- consent ----------------

    @PostMapping("/biometric/consent")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ConsentResponse> recordConsent(@Valid @RequestBody ConsentRequest request) {
        return ApiResponse.<ConsentResponse>builder()
                .result(biometricService.recordConsent(me(), request)).build();
    }

    @DeleteMapping("/biometric/consent")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ConsentResponse> withdrawConsent() {
        return ApiResponse.<ConsentResponse>builder()
                .result(biometricService.withdrawConsent(me())).build();
    }

    @GetMapping("/biometric/consent")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ConsentResponse>> myConsents() {
        return ApiResponse.<List<ConsentResponse>>builder()
                .result(biometricService.myConsents(me())).build();
    }

    // ---------------- enrollment & lifecycle ----------------

    @PostMapping("/biometric/enroll")
    @PreAuthorize("hasAuthority('BIOMETRIC_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<EnrollmentResponse> enroll(@Valid @RequestBody EnrollmentRequest request) {
        return ApiResponse.<EnrollmentResponse>builder()
                .result(biometricService.enroll(me(), request)).build();
    }

    @GetMapping("/biometric/profile")
    @PreAuthorize("hasAuthority('BIOMETRIC_READ')")
    public ApiResponse<ProfileResponse> myProfile() {
        return ApiResponse.<ProfileResponse>builder()
                .result(biometricService.myProfile(me())).build();
    }

    @PostMapping("/biometric/profile/{id}/revoke")
    @PreAuthorize("hasAuthority('BIOMETRIC_WRITE')")
    public ApiResponse<Void> revoke(@PathVariable String id,
            @RequestParam(required = false) String reason) {
        biometricService.revokeProfile(me(), id, reason != null ? reason : "owner request");
        return ApiResponse.<Void>builder().build();
    }

    @PostMapping("/biometric/profile/{id}/purge")
    @PreAuthorize("hasAuthority('BIOMETRIC_WRITE')")
    public ApiResponse<Void> purge(@PathVariable String id) {
        biometricService.purgeProfile(me(), id);
        return ApiResponse.<Void>builder().build();
    }
}
