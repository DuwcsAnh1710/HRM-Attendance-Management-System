package com.example.hrms.features.auth.dto;

import jakarta.validation.constraints.Pattern;

public record RefreshTokenRequest(@Pattern(regexp = "[A-Za-z0-9_-]{86}") String refreshToken) {
    @Override
    public String toString() {
        return "RefreshTokenRequest";
    }
}
