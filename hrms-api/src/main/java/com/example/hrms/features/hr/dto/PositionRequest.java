package com.example.hrms.features.hr.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PositionRequest {
    @NotBlank
    @Size(max = 30)
    String positionCode;

    @NotBlank
    @Size(max = 150)
    String positionName;

    @Size(max = 5000)
    String description;
}
