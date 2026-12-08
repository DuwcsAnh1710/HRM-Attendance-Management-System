package com.example.hrms.features.notification;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/me/notifications")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService notifications;

    @GetMapping
    public ApiResponse<NotificationService.Inbox> list(JwtAuthenticationToken actor,
            @RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new AppException(ErrorCode.INVALID_REQUEST);
        return ApiResponse.<NotificationService.Inbox>builder()
                .result(notifications.inbox(UUID.fromString(actor.getName()), unreadOnly, page, size)).build();
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<Void> read(JwtAuthenticationToken actor, @PathVariable UUID id) {
        notifications.markRead(UUID.fromString(actor.getName()), id);
        return ApiResponse.<Void>builder().build();
    }

    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Integer>> readAll(JwtAuthenticationToken actor) {
        int sent = notifications.markAllRead(UUID.fromString(actor.getName()));
        return ApiResponse.<Map<String, Integer>>builder().result(Map.of("updatedCount", sent)).build();
    }
}
