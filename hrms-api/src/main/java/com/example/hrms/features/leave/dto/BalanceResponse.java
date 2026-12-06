package com.example.hrms.features.leave.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BalanceResponse {
    String employeeId;
    Integer balanceYear;
    List<Entry> entries;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class Entry {
        String leaveTypeId;
        String typeCode;
        String typeName;
        BigDecimal allocatedDays;
        BigDecimal usedDays;
        BigDecimal remainingDays;
    }
}
