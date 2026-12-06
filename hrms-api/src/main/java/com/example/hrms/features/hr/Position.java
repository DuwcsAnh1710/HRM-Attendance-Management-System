package com.example.hrms.features.hr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.UUID;

@Entity
@Table(name = "positions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Position {
    @Id
    @Column(name = "position_id")
    UUID positionId;

    @Column(name = "position_code", nullable = false, length = 30)
    String positionCode;

    @Column(name = "position_name", nullable = false, length = 150)
    String positionName;

    @Column(columnDefinition = "text")
    String description;

    @Column(nullable = false, length = 20)
    String status;

    // NOTE: ERD 3.0 defines created_at/updated_at on positions, but the current
    // DB (V1 schema) has no such columns; schema change deferred to a V4 migration.
}
