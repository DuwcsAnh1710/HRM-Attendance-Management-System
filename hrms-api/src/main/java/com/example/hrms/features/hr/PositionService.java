package com.example.hrms.features.hr;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.hr.dto.PositionRequest;
import com.example.hrms.features.hr.dto.PositionResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PositionService {

    PositionRepository positionRepository;

    public PositionResponse create(PositionRequest request) {
        if (positionRepository.existsByPositionName(request.getPositionName()))
            throw new AppException(ErrorCode.POSITION_EXISTED);
        Position p = Position.builder()
                .positionId(UUID.randomUUID())
                .positionCode(request.getPositionCode())
                .positionName(request.getPositionName())
                .description(request.getDescription())
                .status("ACTIVE")
                .build();
        return toResponse(positionRepository.save(p));
    }

    public PositionResponse update(String id, PositionRequest request) {
        Position p = positionRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.POSITION_NOT_FOUND));
        p.setPositionName(request.getPositionName());
        p.setDescription(request.getDescription());
        return toResponse(positionRepository.save(p));
    }

    public PositionResponse get(String id) {
        return toResponse(positionRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.POSITION_NOT_FOUND)));
    }

    public Page<PositionResponse> search(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("positionName").ascending());
        Page<Position> result;
        if (keyword == null || keyword.isBlank()) {
            result = positionRepository.findAll(pageable);
        } else {
            result = positionRepository.findByPositionNameContainingIgnoreCase(keyword, pageable);
        }
        return result.map(this::toResponse);
    }

    public void delete(String id) {
        Position p = positionRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new AppException(ErrorCode.POSITION_NOT_FOUND));
        p.setStatus("INACTIVE");
        positionRepository.save(p);
    }

    private PositionResponse toResponse(Position p) {
        return PositionResponse.builder()
                .positionId(p.getPositionId().toString())
                .positionCode(p.getPositionCode())
                .positionName(p.getPositionName())
                .description(p.getDescription())
                .status(p.getStatus())
                .build();
    }
}
