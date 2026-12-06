package com.example.hrms.features.shift;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.UUID;

@Entity
@Table(name = "shift_assignment_days")
@IdClass(ShiftAssignmentDayId.class)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ShiftAssignmentDay {
    @Id
    @Column(name = "assignment_id")
    UUID assignmentId;

    @Id
    @Column(name = "day_of_week")
    Short dayOfWeek;
}
