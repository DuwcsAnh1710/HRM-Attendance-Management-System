package com.example.hrms.features.shift;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class ShiftAssignmentDayId implements Serializable {
    private UUID assignmentId;
    private Short dayOfWeek;

    public ShiftAssignmentDayId() {
    }

    public ShiftAssignmentDayId(UUID assignmentId, Short dayOfWeek) {
        this.assignmentId = assignmentId;
        this.dayOfWeek = dayOfWeek;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        ShiftAssignmentDayId that = (ShiftAssignmentDayId) o;
        return Objects.equals(assignmentId, that.assignmentId) && Objects.equals(dayOfWeek, that.dayOfWeek);
    }

    @Override
    public int hashCode() {
        return Objects.hash(assignmentId, dayOfWeek);
    }
}
