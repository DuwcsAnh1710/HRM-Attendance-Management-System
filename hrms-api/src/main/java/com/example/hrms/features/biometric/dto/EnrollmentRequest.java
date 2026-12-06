package com.example.hrms.features.biometric.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EnrollmentRequest {
    /** Base64-encoded float32 LE embedding vector */
    @NotBlank
    String embeddingBase64;

    @NotNull
    Integer dimension;

    @NotBlank
    @Size(max = 100)
    String modelVersion;
}
