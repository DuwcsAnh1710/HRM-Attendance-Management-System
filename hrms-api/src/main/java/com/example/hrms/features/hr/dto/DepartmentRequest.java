package com.example.hrms.features.hr.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DepartmentRequest {
    @NotBlank
    @Size(max = 30)
    String departmentCode;

    @NotBlank
    @Size(max = 150)
    String departmentName;

    @Size(max = 5000)
    String description;

    String managerId;

    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @JsonIgnore
    boolean managerIdProvided;

    @JsonSetter("managerId")
    public void setManagerId(String managerId) {
        this.managerId = managerId;
        this.managerIdProvided = true;
    }

    public boolean hasManagerId() {
        return managerIdProvided;
    }
}
