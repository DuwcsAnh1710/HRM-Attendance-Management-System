package com.example.hrms.features.location;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.attendance.AttendanceService;
import com.example.hrms.features.location.dto.WorkLocationRequest;
import com.example.hrms.features.location.dto.WorkLocationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkLocationService {

    private final WorkLocationRepository locations;
    private final AttendancePolicyRepository policies;
    private final AttendancePolicyLocationRepository policyLocations;

    @Transactional(readOnly = true)
    public Page<WorkLocationResponse> list(Pageable page) {
        return locations.findAll(page).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public WorkLocationResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public WorkLocationResponse create(WorkLocationRequest request) {
        policies.lockConfiguration();
        var location = new WorkLocation();
        location.setLocationId(UUID.randomUUID());
        location.setCreatedAt(Instant.now());
        location.setStatus("ACTIVE");
        return apply(location, request);
    }

    @Transactional
    public WorkLocationResponse update(UUID id, WorkLocationRequest request) {
        policies.lockConfiguration();
        return apply(find(id), request);
    }

    @Transactional
    public WorkLocationResponse deactivate(UUID id) {
        policies.lockConfiguration();
        var location = find(id);
        changeStatus(location, "INACTIVE");
        return toResponse(location);
    }

    private WorkLocationResponse apply(WorkLocation location, WorkLocationRequest request) {
        var code = request.locationCode().strip();
        if (locations.findByLocationCode(code).filter(l -> !l.getLocationId().equals(location.getLocationId())).isPresent()) {
            throw new AppException(ErrorCode.LOCATION_EXISTED);
        }
        if (request.status() != null) {
            changeStatus(location, request.status());
        }
        location.setLocationCode(code);
        location.setLocationName(request.locationName().strip());
        location.setAddress(request.address());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        return toResponse(locations.save(location));
    }

    private void changeStatus(WorkLocation location, String status) {
        if ("ACTIVE".equals(location.getStatus()) && "INACTIVE".equals(status)
                && policyLocations.isRequiredByPolicy(location.getLocationId(),
                        LocalDate.now(AttendanceService.BUSINESS_ZONE))) {
            throw new AppException(ErrorCode.LOCATION_IN_USE);
        }
        location.setStatus(status);
    }

    private WorkLocation find(UUID id) {
        return locations.findById(id).orElseThrow(() -> new AppException(ErrorCode.LOCATION_NOT_FOUND));
    }

    private WorkLocationResponse toResponse(WorkLocation l) {
        return new WorkLocationResponse(l.getLocationId(), l.getLocationCode(), l.getLocationName(), l.getAddress(),
                l.getLatitude(), l.getLongitude(), l.getStatus(), l.getCreatedAt());
    }
}
