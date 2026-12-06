package com.example.hrms.features.auth;

import com.example.hrms.common.request.AuthenticationRequest;
import com.example.hrms.common.request.IntrospectRequest;
import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.common.response.IntrospectResponse;
import com.example.hrms.features.auth.dto.AuthenticationResponse;
import com.example.hrms.features.auth.dto.ChangePasswordRequest;
import com.example.hrms.features.auth.dto.EmployeeProfileResponse;
import com.nimbusds.jose.JOSEException;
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

    @PostMapping("/log-in")
    public ApiResponse<AuthenticationResponse> authenticate(@jakarta.validation.Valid @RequestBody AuthenticationRequest request) {
        var result = authenticationService.authenticate(request);
        return ApiResponse.<AuthenticationResponse>builder().result(result).build();
    }

    @PostMapping("/introspect")
    public ApiResponse<IntrospectResponse> authenticate(@RequestBody IntrospectRequest request)
            throws ParseException, JOSEException {
        var result = authenticationService.introspect(request);
        return ApiResponse.<IntrospectResponse>builder().result(result).build();
    }

    @PostMapping("/log-out")
    public ApiResponse<Void> logout(@RequestHeader("Authorization") String authorization)
            throws ParseException, JOSEException {
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        authenticationService.logout(token);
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
