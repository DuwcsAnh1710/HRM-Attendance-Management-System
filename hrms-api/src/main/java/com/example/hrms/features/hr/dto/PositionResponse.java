package com.example.hrms.features.hr.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PositionResponse {
    String positionId;
    String positionCode;
    String positionName;
    String description;
    String status;
}
