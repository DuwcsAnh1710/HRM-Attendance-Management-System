package com.example.hrms.features.location;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WorkLocationRepository extends JpaRepository<WorkLocation, UUID> {
    Optional<WorkLocation> findByLocationCode(String locationCode);
}
