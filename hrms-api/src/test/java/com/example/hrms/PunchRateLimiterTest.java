package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.features.attendance.PunchRateLimiter;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PunchRateLimiterTest {

    @Test
    void secondPunchWithinWindow_throws() {
        var limiter = new PunchRateLimiter();
        UUID emp = UUID.randomUUID();
        assertThatCode(() -> limiter.check(emp)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.check(emp)).isInstanceOf(AppException.class);
    }

    @Test
    void differentEmployees_independent() {
        var limiter = new PunchRateLimiter();
        assertThatCode(() -> {
            limiter.check(UUID.randomUUID());
            limiter.check(UUID.randomUUID());
        }).doesNotThrowAnyException();
    }
}
