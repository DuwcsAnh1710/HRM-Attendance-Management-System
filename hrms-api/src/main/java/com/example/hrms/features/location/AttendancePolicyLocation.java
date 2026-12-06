package com.example.hrms.features.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance_policy_locations")
@Getter
@Setter
@NoArgsConstructor
public class AttendancePolicyLocation {
    @Id
    @Column(name = "policy_location_id")
    private UUID policyLocationId;

    @Column(name = "policy_id", nullable = false)
    private UUID policyId;

    @Column(name = "location_id", nullable = false)
    private UUID locationId;

    @Column(name = "allowed_radius_meters", nullable = false)
    private Integer allowedRadiusMeters;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;
}
