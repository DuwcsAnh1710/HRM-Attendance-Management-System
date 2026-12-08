package com.example.hrms.features.auth;

import com.example.hrms.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/auth")
@Slf4j
class PasswordRecoveryController {
    record ForgotRequest(@NotBlank @Email @Size(max = 150) String email) {}

    record ResetRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
                        @NotBlank @Size(min = 8, max = 100, message = "PASSWORD_INVALID") String newPassword) {
        @Override
        public String toString() {
            return "ResetRequest";
        }
    }

    private final PasswordResetService recovery;
    private final PasswordRecoveryRateLimiter attempts;
    private final TaskExecutor executor;

    PasswordRecoveryController(PasswordResetService recovery, PasswordRecoveryRateLimiter attempts,
                               @Qualifier("passwordRecoveryExecutor") TaskExecutor executor) {
        this.recovery = recovery;
        this.attempts = attempts;
        this.executor = executor;
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgot(@Valid @RequestBody ForgotRequest request, HttpServletRequest http) {
        String email = request.email().toLowerCase(Locale.ROOT);
        String ip = http.getRemoteAddr();
        attempts.forgot(ip, email);
        executor.execute(() -> {
            try {
                recovery.issue(email, ip);
            } catch (Exception error) {
                log.warn("Password recovery task failed ({})", error.getClass().getSimpleName());
            }
        });
        return ApiResponse.<Void>builder()
                .message("Nếu tài khoản đủ điều kiện, hướng dẫn đặt lại mật khẩu sẽ được gửi qua email.")
                .build();
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> reset(@Valid @RequestBody ResetRequest request, HttpServletRequest http) {
        attempts.reset(http.getRemoteAddr());
        recovery.reset(request.token(), request.newPassword());
        return ApiResponse.<Void>builder().build();
    }
}
