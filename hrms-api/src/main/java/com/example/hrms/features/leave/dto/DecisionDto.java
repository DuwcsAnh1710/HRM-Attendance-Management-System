package com.example.hrms.features.leave.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DecisionDto {
    /** APPROVED / REJECTED */
    @NotNull
    String decision;

    @Size(max = 5000)
    String comments;
}
