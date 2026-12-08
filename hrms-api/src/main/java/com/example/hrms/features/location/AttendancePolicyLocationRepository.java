package com.example.hrms.features.location;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AttendancePolicyLocationRepository extends JpaRepository<AttendancePolicyLocation, UUID> {
    List<AttendancePolicyLocation> findByPolicyIdAndLocationId(UUID policyId, UUID locationId);

    List<AttendancePolicyLocation> findByPolicyId(UUID policyId);

    List<AttendancePolicyLocation> findByLocationId(UUID locationId);

    List<AttendancePolicyLocation> findByPolicyIdInOrderByEffectiveFromAscPolicyLocationIdAsc(Collection<UUID> ids);

    @Query("""
            select count(pl) > 0 from AttendancePolicyLocation pl
            join AttendancePolicy p on p.policyId = pl.policyId
            where pl.locationId = :id and p.status = 'ACTIVE' and p.requireGps = true
              and (p.effectiveTo is null or p.effectiveTo >= :today)
              and (pl.effectiveTo is null or pl.effectiveTo >= :today)
              and (p.effectiveTo is null or p.effectiveTo >= pl.effectiveFrom)
              and (pl.effectiveTo is null or pl.effectiveTo >= p.effectiveFrom)
            """)
    boolean isRequiredByPolicy(@Param("id") UUID locationId, @Param("today") LocalDate today);

    @Query("""
            select l.locationId as locationId, l.locationName as locationName,
                   l.latitude as latitude, l.longitude as longitude,
                   pl.allowedRadiusMeters as allowedRadiusMeters
            from AttendancePolicyLocation pl join WorkLocation l on l.locationId = pl.locationId
            where pl.policyId = :policyId and l.status = 'ACTIVE'
              and l.latitude is not null and l.longitude is not null
              and pl.effectiveFrom <= :date and (pl.effectiveTo is null or pl.effectiveTo >= :date)
            order by pl.effectiveFrom desc, pl.policyLocationId
            """)
    List<Geofence> findActiveGeofences(@Param("policyId") UUID policyId, @Param("date") LocalDate date);

    interface Geofence {
        UUID getLocationId();
        String getLocationName();
        BigDecimal getLatitude();
        BigDecimal getLongitude();
        Integer getAllowedRadiusMeters();
    }
}
