package com.example.hrms.features.rbac;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class EmployeeRoleId implements Serializable {
    private UUID employeeId;
    private UUID roleId;

    public EmployeeRoleId() {
    }

    public EmployeeRoleId(UUID employeeId, UUID roleId) {
        this.employeeId = employeeId;
        this.roleId = roleId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        EmployeeRoleId that = (EmployeeRoleId) o;
        return Objects.equals(employeeId, that.employeeId) && Objects.equals(roleId, that.roleId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(employeeId, roleId);
    }
}
