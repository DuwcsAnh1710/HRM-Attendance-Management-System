package com.example.hrms.features.hr;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PositionRepository extends JpaRepository<Position, UUID> {
    Optional<Position> findByPositionCode(String positionCode);

    boolean existsByPositionName(String positionName);

    Page<Position> findByPositionNameContainingIgnoreCase(String keyword, Pageable pageable);
}
