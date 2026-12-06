package com.example.hrms.features.biometric.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EnrollmentResponse {
    String profileId;
    String status;
    Instant enrolledAt;
    boolean replaced;
}
