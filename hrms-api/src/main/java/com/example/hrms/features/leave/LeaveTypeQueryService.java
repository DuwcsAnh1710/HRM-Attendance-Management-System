package com.example.hrms.features.leave;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LeaveTypeQueryService {

    LeaveTypeRepository leaveTypeRepository;

    public List<LeaveType> all() {
        return leaveTypeRepository.findAll();
    }
}
