package com.example.hrms.features.shift;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "work_shifts")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class WorkShift {
    @Id
    @Column(name = "shift_id")
    UUID shiftId;

    @Column(name = "shift_code", nullable = false, length = 30)
    String shiftCode;

    @Column(name = "shift_name", nullable = false, length = 100)
    String shiftName;

    @Column(name = "start_time", nullable = false)
    LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    LocalTime endTime;

    @Column(name = "break_minutes", nullable = false)
    Integer breakMinutes;

    @Column(name = "late_grace_minutes", nullable = false)
    Integer lateGraceMinutes;

    @Column(name = "early_leave_grace_minutes", nullable = false)
    Integer earlyLeaveGraceMinutes;

    @Column(name = "is_overnight", nullable = false)
    Boolean isOvernight;

    @Column(nullable = false, length = 20)
    String status;
}
