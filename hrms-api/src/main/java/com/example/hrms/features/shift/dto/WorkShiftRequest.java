package com.example.hrms.features.shift.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class WorkShiftRequest {
    @NotBlank
    @Size(max = 30)
    String shiftCode;

    @NotBlank
    @Size(max = 100)
    String shiftName;

    @NotNull
    LocalTime startTime;

    @NotNull
    LocalTime endTime;

    @NotNull
    Integer breakMinutes;

    @NotNull
    Integer lateGraceMinutes;

    @NotNull
    Integer earlyLeaveGraceMinutes;

    @NotNull
    Boolean isOvernight;
}
