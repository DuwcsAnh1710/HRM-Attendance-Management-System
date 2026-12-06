package com.example.hrms.features.biometric.dto;

import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ConsentRequest {
    @Size(max = 100)
    String purpose; // default: attendance_checkin
}
