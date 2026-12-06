package com.example.hrms.features.location;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_locations")
@Getter
@Setter
@NoArgsConstructor
public class WorkLocation {
    @Id
    @Column(name = "location_id")
    private UUID locationId;

    @Column(name = "location_code", nullable = false, length = 30)
    private String locationCode;

    @Column(name = "location_name", nullable = false, length = 150)
    private String locationName;

    @Column(columnDefinition = "text")
    private String address;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
