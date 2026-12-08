package com.example.hrms.features.location;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.location.dto.AttendancePolicyRequest;
import com.example.hrms.features.location.dto.AttendancePolicyResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AttendancePolicyService {

    private final AttendancePolicyRepository policies;
    private final AttendancePolicyLocationRepository policyLocations;
    private final WorkLocationRepository locations;

    @Transactional(readOnly = true)
    public Page<AttendancePolicyResponse> list(Pageable page) {
        var policiesPage = policies.findAll(page);
        var ids = policiesPage.map(AttendancePolicy::getPolicyId).getContent();
        var links = policyLocations.findByPolicyIdInOrderByEffectiveFromAscPolicyLocationIdAsc(ids).stream()
                .collect(Collectors.groupingBy(AttendancePolicyLocation::getPolicyId));
        return policiesPage.map(policy -> toResponse(policy, links.getOrDefault(policy.getPolicyId(), List.of())));
    }

    @Transactional(readOnly = true)
    public AttendancePolicyResponse get(UUID id) {
        return toResponse(find(id), links(id));
    }

    @Transactional
    public AttendancePolicyResponse create(AttendancePolicyRequest request) {
        policies.lockConfiguration();
        var policy = new AttendancePolicy();
        policy.setPolicyId(UUID.randomUUID());
        policy.setStatus("ACTIVE");
        return apply(policy, request, List.of());
    }

    @Transactional
    public AttendancePolicyResponse update(UUID id, AttendancePolicyRequest request) {
        policies.lockConfiguration();
        return apply(find(id), request, links(id));
    }

    @Transactional
    public AttendancePolicyResponse deactivate(UUID id) {
        policies.lockConfiguration();
        var policy = find(id);
        policy.setStatus("INACTIVE");
        return toResponse(policy, links(id));
    }

    private AttendancePolicyResponse apply(AttendancePolicy policy, AttendancePolicyRequest request,
            List<AttendancePolicyLocation> existing) {
        var code = request.policyCode().strip();
        var status = request.status() == null ? policy.getStatus() : request.status();
        boolean active = "ACTIVE".equals(status);
        if (request.effectiveTo() != null && request.effectiveTo().isBefore(request.effectiveFrom())) {
            throw new AppException(ErrorCode.INVALID_DATE_RANGE);
        }
        if (request.requireLiveness() && !request.requireFace()) {
            throw new AppException(ErrorCode.POLICY_LIVENESS_REQUIRES_FACE);
        }
        if (policies.findByPolicyCode(code).filter(p -> !p.getPolicyId().equals(policy.getPolicyId())).isPresent()) {
            throw new AppException(ErrorCode.POLICY_EXISTED);
        }
        if (active && policies.hasOverlappingActivePolicy(policy.getPolicyId(), request.effectiveFrom(),
                request.effectiveTo())) {
            throw new AppException(ErrorCode.POLICY_DATE_OVERLAP);
        }

        var links = request.locations() == null ? existing : newLinks(policy.getPolicyId(), request);
        if (active && request.requireGps() && links.stream().noneMatch(link -> usable(link, request))) {
            throw new AppException(ErrorCode.NO_GEOFENCE);
        }
        policy.setPolicyCode(code);
        policy.setPolicyName(request.policyName().strip());
        policy.setStatus(status);
        policy.setRequireGps(request.requireGps());
        policy.setRequireFace(request.requireFace());
        policy.setRequireLiveness(request.requireLiveness());
        policy.setMaxGpsAccuracyMeters(request.maxGpsAccuracyMeters());
        policy.setFaceMatchThreshold(request.faceMatchThreshold());
        policy.setEffectiveFrom(request.effectiveFrom());
        policy.setEffectiveTo(request.effectiveTo());
        // Flush the parent before inserting new geofence rows with a scalar FK.
        var saved = policies.saveAndFlush(policy);
        if (request.locations() != null) {
            policyLocations.deleteAll(existing);
            policyLocations.saveAll(links);
        }
        return toResponse(saved, links);
    }

    private boolean usable(AttendancePolicyLocation link, AttendancePolicyRequest request) {
        return (request.effectiveTo() == null || !link.getEffectiveFrom().isAfter(request.effectiveTo()))
                && (link.getEffectiveTo() == null || !link.getEffectiveTo().isBefore(request.effectiveFrom()))
                && locations.findById(link.getLocationId())
                        .filter(l -> "ACTIVE".equals(l.getStatus()) && l.getLatitude() != null && l.getLongitude() != null)
                        .isPresent();
    }

    private List<AttendancePolicyLocation> newLinks(UUID policyId, AttendancePolicyRequest request) {
        var seen = new HashSet<UUID>();
        return request.locations().stream().map(item -> {
            if (!seen.add(item.locationId())) {
                throw new AppException(ErrorCode.POLICY_DUPLICATE_LOCATION);
            }
            var location = locations.findById(item.locationId())
                    .orElseThrow(() -> new AppException(ErrorCode.LOCATION_NOT_FOUND));
            if (!"ACTIVE".equals(location.getStatus()) || location.getLatitude() == null || location.getLongitude() == null) {
                throw new AppException(ErrorCode.POLICY_LOCATION_UNAVAILABLE);
            }
            var link = new AttendancePolicyLocation();
            link.setPolicyLocationId(UUID.randomUUID());
            link.setPolicyId(policyId);
            link.setLocationId(location.getLocationId());
            link.setAllowedRadiusMeters(item.allowedRadiusMeters());
            link.setEffectiveFrom(request.effectiveFrom());
            link.setEffectiveTo(request.effectiveTo());
            return link;
        }).toList();
    }

    private AttendancePolicy find(UUID id) {
        return policies.findById(id).orElseThrow(() -> new AppException(ErrorCode.POLICY_NOT_FOUND));
    }

    private List<AttendancePolicyLocation> links(UUID id) {
        return policyLocations.findByPolicyIdInOrderByEffectiveFromAscPolicyLocationIdAsc(List.of(id));
    }

    private AttendancePolicyResponse toResponse(AttendancePolicy p, List<AttendancePolicyLocation> links) {
        var geofences = links.stream()
                .map(l -> new AttendancePolicyResponse.Geofence(l.getLocationId(), l.getAllowedRadiusMeters(),
                        l.getEffectiveFrom(), l.getEffectiveTo())).toList();
        return new AttendancePolicyResponse(p.getPolicyId(), p.getPolicyCode(), p.getPolicyName(), p.getRequireFace(),
                p.getRequireLiveness(), p.getRequireGps(), p.getMaxGpsAccuracyMeters(), p.getFaceMatchThreshold(),
                p.getEffectiveFrom(), p.getEffectiveTo(), p.getStatus(), geofences);
    }
}
