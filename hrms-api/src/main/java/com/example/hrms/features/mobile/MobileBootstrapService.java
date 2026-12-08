package com.example.hrms.features.mobile;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.attendance.AttendanceService;
import com.example.hrms.features.biometric.BiometricConsent;
import com.example.hrms.features.biometric.BiometricConsentRepository;
import com.example.hrms.features.biometric.EmployeeBiometricProfile;
import com.example.hrms.features.biometric.EmployeeBiometricProfileRepository;
import com.example.hrms.features.biometric.FaceVerificationService;
import com.example.hrms.features.hr.Department;
import com.example.hrms.features.hr.DepartmentRepository;
import com.example.hrms.features.hr.Employee;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.hr.Position;
import com.example.hrms.features.hr.PositionRepository;
import com.example.hrms.features.location.AttendancePolicy;
import com.example.hrms.features.location.AttendancePolicyLocationRepository;
import com.example.hrms.features.location.AttendancePolicyRepository;
import com.example.hrms.features.mobile.dto.MobileBootstrapResponse;
import com.example.hrms.features.mobile.dto.MobileBootstrapResponse.*;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.PermissionRepository;
import com.example.hrms.features.rbac.RoleRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class MobileBootstrapService {

    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    PositionRepository positionRepository;
    EmployeeRoleRepository employeeRoleRepository;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;
    AttendancePolicyRepository policyRepository;
    AttendancePolicyLocationRepository policyLocationRepository;
    BiometricConsentRepository consentRepository;
    EmployeeBiometricProfileRepository biometricProfileRepository;
    FaceVerificationService faceVerificationService;

    /**
     * Aggregated initialization payload for the Mobile App:
     * profile, attendance eligibility, active policy, biometric state, and feature flags.
     */
    public MobileBootstrapResponse bootstrap(UUID employeeId) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!"ACTIVE".equals(employee.getStatus())) {
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        }

        List<String> roles = employeeRoleRepository.findByEmployeeId(employeeId).stream()
                .map(er -> roleRepository.findById(er.getRoleId()))
                .flatMap(Optional::stream)
                .map(r -> r.getRoleCode())
                .toList();
        List<String> permissions = permissionRepository.findPermissionCodesByEmployeeId(employeeId)
                .stream().distinct().sorted().toList();

        String departmentName = employee.getDepartmentId() == null ? null
                : departmentRepository.findById(employee.getDepartmentId())
                        .map(Department::getDepartmentName).orElse(null);
        String positionName = employee.getPositionId() == null ? null
                : positionRepository.findById(employee.getPositionId())
                        .map(Position::getPositionName).orElse(null);

        EmployeeInfo employeeInfo = EmployeeInfo.builder()
                .employeeId(employee.getEmployeeId().toString())
                .employeeCode(employee.getEmployeeCode())
                .fullName(employee.getFullName())
                .email(employee.getEmail())
                .phone(employee.getPhone())
                .cccdNumber(employee.getCccdNumber())
                .nationality(employee.getNationality())
                .placeOfOrigin(employee.getPlaceOfOrigin())
                .permanentAddress(employee.getPermanentAddress())
                .cccdIssueDate(employee.getCccdIssueDate())
                .cccdExpiryDate(employee.getCccdExpiryDate())
                .identityVerified(employee.isIdentityVerified())
                .identityVerifiedAt(employee.getIdentityVerifiedAt())
                .identityVerificationMethod(employee.getIdentityVerificationMethod())
                .avatarUrl(employee.getAvatarUrl())
                .status(employee.getStatus())
                .departmentName(departmentName)
                .positionName(positionName)
                .roles(roles)
                .permissions(permissions)
                .build();

        boolean hasCheckInPermission = permissions.contains("ATTENDANCE_CHECKIN");
        EligibilityInfo eligibilityInfo = EligibilityInfo.builder()
                .attendanceEligible(hasCheckInPermission)
                .reason(hasCheckInPermission ? "REQUIRED" : "MISSING_ATTENDANCE_PERMISSION")
                .build();

        LocalDate today = LocalDate.now(AttendanceService.BUSINESS_ZONE);
        PolicyInfo policyInfo = policyRepository.findActiveByDate(today)
                .map(policy -> toPolicyInfo(policy, today))
                .orElse(null);

        List<BiometricConsent> consents = consentRepository.findByEmployeeIdOrderByRecordedAtDesc(employeeId);
        String consentStatus = consents.isEmpty() ? "NONE" : consents.get(0).getConsentStatus();
        boolean consentRecorded = "RECORDED".equals(consentStatus);

        Optional<EmployeeBiometricProfile> activeProfile = biometricProfileRepository.findActiveProfile(employeeId);
        BiometricInfo biometricInfo = BiometricInfo.builder()
                .consentRecorded(consentRecorded)
                .consentStatus(consentStatus)
                .profileId(activeProfile.map(p -> p.getProfileId().toString()).orElse(null))
                .profileStatus(activeProfile.map(EmployeeBiometricProfile::getStatus).orElse("NONE"))
                .faceServiceAvailable(faceVerificationService.isAvailable())
                .build();

        FeatureFlags features = FeatureFlags.builder()
                .canCheckIn(hasCheckInPermission)
                .canEnrollBiometric(permissions.contains("BIOMETRIC_WRITE"))
                .canRequestLeave(permissions.contains("LEAVE_REQUEST"))
                .canRequestAdjustment(permissions.contains("ATTENDANCE_ADJUST"))
                .build();

        return MobileBootstrapResponse.builder()
                .employee(employeeInfo)
                .eligibility(eligibilityInfo)
                .policy(policyInfo)
                .biometric(biometricInfo)
                .features(features)
                .build();
    }

    private PolicyInfo toPolicyInfo(AttendancePolicy policy, LocalDate date) {
        List<LocationInfo> locations = policyLocationRepository.findActiveGeofences(policy.getPolicyId(), date).stream()
                .map(location -> LocationInfo.builder()
                        .locationId(location.getLocationId().toString())
                        .locationName(location.getLocationName())
                        .latitude(location.getLatitude())
                        .longitude(location.getLongitude())
                        .allowedRadiusMeters(location.getAllowedRadiusMeters())
                        .build())
                .toList();

        return PolicyInfo.builder()
                .policyId(policy.getPolicyId().toString())
                .policyCode(policy.getPolicyCode())
                .policyName(policy.getPolicyName())
                .requireFace(Boolean.TRUE.equals(policy.getRequireFace()))
                .requireLiveness(Boolean.TRUE.equals(policy.getRequireLiveness()))
                .requireGps(Boolean.TRUE.equals(policy.getRequireGps()))
                .maxGpsAccuracyMeters(policy.getMaxGpsAccuracyMeters())
                .faceMatchThreshold(policy.getFaceMatchThreshold())
                .locations(locations)
                .build();
    }
}
