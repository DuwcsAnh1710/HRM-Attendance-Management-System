package com.example.hrms.features.auth;

import com.example.hrms.common.request.AuthenticationRequest;
import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.common.request.IntrospectRequest;
import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.common.response.IntrospectResponse;
import com.example.hrms.features.auth.dto.AuthenticationResponse;
import com.example.hrms.features.auth.dto.ChangePasswordRequest;
import com.example.hrms.features.auth.dto.EmployeeProfileResponse;
import com.example.hrms.features.auth.dto.RefreshTokenRequest;
import com.nimbusds.jose.JOSEException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.web.bind.annotation.*;

import java.text.ParseException;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationController {

    AuthenticationService authenticationService;
    LoginRateLimiter loginRateLimiter;

    @PostMapping("/log-in")
    public ApiResponse<AuthenticationResponse> authenticate(
            @jakarta.validation.Valid @RequestBody AuthenticationRequest request,
            HttpServletRequest httpRequest) {
        loginRateLimiter.checkAndRecord(resolveClientIp(httpRequest), request.getUsername());
        var result = authenticationService.authenticate(request, httpRequest.getHeader("User-Agent"),
                httpRequest.getRemoteAddr());
        return ApiResponse.<AuthenticationResponse>builder().result(result).build();
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthenticationResponse> refresh(@Valid @RequestBody RefreshTokenRequest request,
            HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        loginRateLimiter.checkRefreshAndRecord(ip);
        var result = authenticationService.refresh(request.refreshToken(), httpRequest.getHeader("User-Agent"), ip)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        return ApiResponse.<AuthenticationResponse>builder().result(result).build();
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    @PostMapping("/introspect")
    public ApiResponse<IntrospectResponse> authenticate(@RequestBody IntrospectRequest request)
            throws ParseException, JOSEException {
        var result = authenticationService.introspect(request);
        return ApiResponse.<IntrospectResponse>builder().result(result).build();
    }

    @PostMapping({"/log-out", "/logout"})
    public ApiResponse<Void> logout(@RequestHeader("Authorization") String authorization,
            @Valid @RequestBody(required = false) RefreshTokenRequest request)
            throws ParseException, JOSEException {
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        authenticationService.logout(token, request == null ? null : request.refreshToken());
        return ApiResponse.<Void>builder().build();
    }

    @GetMapping("/me")
    public ApiResponse<EmployeeProfileResponse> me() {
        return ApiResponse.<EmployeeProfileResponse>builder()
                .result(authenticationService.me())
                .build();
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(@RequestBody ChangePasswordRequest request) {
        authenticationService.changePassword(request);
        return ApiResponse.<Void>builder().build();
    }
}
