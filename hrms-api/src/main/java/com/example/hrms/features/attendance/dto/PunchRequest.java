package com.example.hrms.features.attendance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PunchRequest {
    /**
     * client-reported coordinates; verified server-side against the policy geofence
     */
    @NotNull
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    BigDecimal latitude;

    @NotNull
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    BigDecimal longitude;

    /** client-reported GPS accuracy in meters; verified against policy max */
    @NotNull
    @DecimalMin("0.0")
    BigDecimal gpsAccuracyMeters;

    /** optional client-side idempotency key (device-generated UUID) */
    String clientRequestId;

    /**
     * Base64 float32 LE embedding, required when the active policy has
     * require_face=true (legacy M5.1). Ignored (never logged) when face is not required.
     */
    String faceEmbeddingBase64;

    /**
     * M5.2 probe image (Base64-encoded JPEG/PNG) sent by Mobile App.
     * Preferred over faceEmbeddingBase64 when M5.2 Python Face Service is active.
     */
    String faceImageBase64;

    /** Optional MIME type for faceImageBase64 (default image/jpeg). */
    String faceImageMimeType;
}
