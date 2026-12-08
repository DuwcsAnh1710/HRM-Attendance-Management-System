package com.example.hrms.features.auth;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.common.request.AuthenticationRequest;
import com.example.hrms.common.request.IntrospectRequest;
import com.example.hrms.common.response.IntrospectResponse;
import com.example.hrms.features.auth.dto.AuthenticationResponse;
import com.example.hrms.features.auth.dto.ChangePasswordRequest;
import com.example.hrms.features.auth.dto.EmployeeProfileResponse;
import com.example.hrms.features.hr.DepartmentRepository;
import com.example.hrms.features.hr.Employee;
import com.example.hrms.features.hr.EmployeeRepository;
import com.example.hrms.features.hr.PositionRepository;
import com.example.hrms.features.rbac.EmployeeRoleRepository;
import com.example.hrms.features.rbac.PermissionRepository;
import com.example.hrms.features.rbac.RoleRepository;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationService {

    EmployeeRepository employeeRepository;
    DepartmentRepository departmentRepository;
    PositionRepository positionRepository;
    EmployeeRoleRepository employeeRoleRepository;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;
    PasswordEncoder passwordEncoder;
    InvalidatedTokenRepository invalidatedTokenRepository;

    @NonFinal
    @Value("${app.jwt.secret}")
    String signerKey;

    @NonFinal
    @Value("${app.jwt.expiration:3600000}")
    long expirationMillis;

    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        // legacy login (legacy_users) replaced by employees.email per M1 decision.
        var employee = employeeRepository.findByEmailIgnoreCase(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));

        if (!"ACTIVE".equals(employee.getStatus()))
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);

        if (!passwordEncoder.matches(request.getPassword(), employee.getPasswordHash()))
            throw new AppException(ErrorCode.UNAUTHENTICATED);

        var token = generateToken(employee);
        return AuthenticationResponse.builder()
                .token(token)
                .authenticated(true)
                .build();
    }

    public IntrospectResponse introspect(IntrospectRequest request) throws JOSEException, ParseException {
        var token = request.getToken();
        JWSVerifier verifier = new MACVerifier(signerKey.getBytes());
        SignedJWT signedJWT = SignedJWT.parse(token);
        Date expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();
        boolean revoked = invalidatedTokenRepository.existsById(signedJWT.getJWTClaimsSet().getJWTID());
        boolean stale = issuedBeforePasswordChange(signedJWT,
                UUID.fromString(signedJWT.getJWTClaimsSet().getSubject()));
        var verified = signedJWT.verify(verifier) && expiryTime.after(new Date()) && !revoked && !stale;
        return IntrospectResponse.builder().valid(verified).build();
    }

    public void logout(String bearerToken) throws ParseException, JOSEException {
        var signedJWT = verifyToken(bearerToken);
        String jti = signedJWT.getJWTClaimsSet().getJWTID();
        Date expiry = signedJWT.getJWTClaimsSet().getExpirationTime();
        InvalidatedToken invalidated = InvalidatedToken.builder()
                .id(jti)
                .expiryTime(expiry.toInstant())
                .build();
        try {
            invalidatedTokenRepository.save(invalidated);
        } catch (DataIntegrityViolationException ignored) {
            // token already invalidated
        }
    }

    private SignedJWT verifyToken(String token) throws JOSEException, ParseException {
        JWSVerifier verifier = new MACVerifier(signerKey.getBytes());
        SignedJWT signedJWT = SignedJWT.parse(token);
        Date expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();
        boolean revoked = invalidatedTokenRepository.existsById(signedJWT.getJWTClaimsSet().getJWTID());
        if (!(signedJWT.verify(verifier) && expiryTime.after(new Date())))
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        if (revoked)
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        if (issuedBeforePasswordChange(signedJWT, employeeId(signedJWT)))
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        return signedJWT;
    }

    private UUID employeeId(SignedJWT signedJWT) {
        try {
            return UUID.fromString(signedJWT.getJWTClaimsSet().getSubject());
        } catch (ParseException e) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
    }

    /**
     * Tokens issued before the employee's last password change are considered
     * revoked even if not explicitly blacklisted.
     */
    private boolean issuedBeforePasswordChange(SignedJWT signedJWT, UUID employeeId) {
        try {
            Date issuedAt = signedJWT.getJWTClaimsSet().getIssueTime();
            return employeeRepository.findById(employeeId)
                    .map(Employee::getPasswordChangedAt)
                    .map(pc -> issuedAt != null && issuedAt.before(Date.from(pc)))
                    .orElse(false);
        } catch (java.text.ParseException e) {
            return false;
        }
    }

    /**
     * /auth/me — resolved from the authenticated JWT subject (employeeId),
     * never from a client-supplied employee_id.
     */
    public EmployeeProfileResponse me() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        UUID employeeId = UUID.fromString(auth.getName());
        var employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        List<String> roles = employeeRoleRepository.findByEmployeeId(employeeId).stream()
                .map(er -> roleRepository.findById(er.getRoleId()))
                .flatMap(Optional::stream)
                .map(r -> r.getRoleCode())
                .toList();
        List<String> permissions = permissionRepository.findPermissionCodesByEmployeeId(employeeId)
                .stream().distinct().sorted().toList();
        String deptName = employee.getDepartmentId() == null ? null
                : departmentRepository.findById(employee.getDepartmentId())
                        .map(d -> d.getDepartmentName()).orElse(null);
        String posName = employee.getPositionId() == null ? null
                : positionRepository.findById(employee.getPositionId())
                        .map(p -> p.getPositionName()).orElse(null);
        return EmployeeProfileResponse.builder()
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
                .departmentId(employee.getDepartmentId() == null ? null : employee.getDepartmentId().toString())
                .departmentName(deptName)
                .positionId(employee.getPositionId() == null ? null : employee.getPositionId().toString())
                .positionName(posName)
                .dateOfBirth(employee.getDateOfBirth())
                .gender(employee.getGender())
                .address(employee.getAddress())
                .hireDate(employee.getHireDate())
                .avatarUrl(employee.getAvatarUrl())
                .status(employee.getStatus())
                .roles(roles)
                .permissions(permissions)
                .build();
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        UUID employeeId = UUID.fromString(auth.getName());
        var employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!passwordEncoder.matches(request.getOldPassword(), employee.getPasswordHash()))
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        employee.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        employee.setPasswordChangedAt(Instant.now());
        employeeRepository.save(employee);
    }

    private String generateToken(Employee employee) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS512);
        List<String> permissions = permissionRepository.findPermissionCodesByEmployeeId(employee.getEmployeeId())
                .stream().distinct().sorted().toList();
        List<String> roles = employeeRoleRepository.findByEmployeeId(employee.getEmployeeId()).stream()
                .map(er -> roleRepository.findById(er.getRoleId()))
                .flatMap(Optional::stream)
                .map(r -> r.getRoleCode())
                .toList();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(employee.getEmployeeId().toString())
                .issuer("hrms-api")
                .issueTime(new Date())
                .expirationTime(new Date(Instant.now().plusMillis(expirationMillis).toEpochMilli()))
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", String.join(" ", permissions))
                .claim("roles", String.join(" ", roles))
                .build();
        try {
            JWSSigner signer = new MACSigner(signerKey.getBytes());
            SignedJWT signedJWT = new SignedJWT(header, claims);
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (JOSEException e) {
            log.error("Cannot sign JWS object");
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION);
        }
    }
}
