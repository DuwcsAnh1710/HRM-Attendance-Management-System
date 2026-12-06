package com.example.hrms.features.hr;

import com.example.hrms.common.response.ApiResponse;
import com.example.hrms.features.hr.dto.PositionRequest;
import com.example.hrms.features.hr.dto.PositionResponse;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/positions")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PositionController {

    PositionService positionService;

    @PostMapping
    @PreAuthorize("hasAuthority('POSITION_WRITE')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PositionResponse> create(@Valid @RequestBody PositionRequest request) {
        return ApiResponse.<PositionResponse>builder()
                .result(positionService.create(request)).build();
    }

    @GetMapping
    @PreAuthorize("hasAuthority('POSITION_READ')")
    public ApiResponse<Page<PositionResponse>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.<Page<PositionResponse>>builder()
                .result(positionService.search(keyword, page, size)).build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('POSITION_READ')")
    public ApiResponse<PositionResponse> get(@PathVariable String id) {
        return ApiResponse.<PositionResponse>builder()
                .result(positionService.get(id)).build();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('POSITION_WRITE')")
    public ApiResponse<PositionResponse> update(@PathVariable String id,
            @Valid @RequestBody PositionRequest request) {
        return ApiResponse.<PositionResponse>builder()
                .result(positionService.update(id, request)).build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('POSITION_WRITE')")
    public ApiResponse<Void> delete(@PathVariable String id) {
        positionService.delete(id);
        return ApiResponse.<Void>builder().build();
    }
}
