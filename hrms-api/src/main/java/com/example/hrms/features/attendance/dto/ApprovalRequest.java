package com.example.hrms.features.attendance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ApprovalRequest {
    @NotNull
    String decision; // APPROVED / REJECTED

    @Size(max = 5000)
    String comments;
}
