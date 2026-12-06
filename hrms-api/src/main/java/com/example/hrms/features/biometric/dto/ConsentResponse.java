package com.example.hrms.features.biometric.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ConsentResponse {
    String consentId;
    String purpose;
    String policyVersion;
    String consentStatus;
    Instant consentedAt;
    Instant withdrawnAt;
    Instant recordedAt;
}
