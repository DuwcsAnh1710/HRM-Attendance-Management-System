package com.example.hrms.features.location;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.location.dto.WorkLocationRequest;
import com.example.hrms.features.location.dto.WorkLocationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/work-locations")
@RequiredArgsConstructor
public class WorkLocationController {

    private final WorkLocationService service;

    @GetMapping
    @PreAuthorize("hasAuthority('LOCATION_READ')")
    public ApiResponse<Page<WorkLocationResponse>> list(@PageableDefault(size = 20, sort = "locationCode") Pageable page) {
        return ApiResponse.<Page<WorkLocationResponse>>builder().result(service.list(page)).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('LOCATION_READ')")
    public ApiResponse<WorkLocationResponse> get(@PathVariable UUID id) {
        return ApiResponse.<WorkLocationResponse>builder().result(service.get(id)).build();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('LOCATION_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<WorkLocationResponse> create(@Valid @RequestBody WorkLocationRequest request) {
        return ApiResponse.<WorkLocationResponse>builder().result(service.create(request)).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LOCATION_WRITE')")
    public ApiResponse<WorkLocationResponse> update(@PathVariable UUID id, @Valid @RequestBody WorkLocationRequest request) {
        return ApiResponse.<WorkLocationResponse>builder().result(service.update(id, request)).build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LOCATION_WRITE')")
    public ApiResponse<WorkLocationResponse> delete(@PathVariable UUID id) {
        return ApiResponse.<WorkLocationResponse>builder().result(service.deactivate(id)).build();
    }
}
