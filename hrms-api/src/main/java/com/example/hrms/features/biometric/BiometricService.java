package com.example.hrms.features.biometric;

import com.example.hrms.features.audit.AdminAuditLogService;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.biometric.dto.ConsentRequest;
import com.example.hrms.features.biometric.dto.ConsentResponse;
import com.example.hrms.features.biometric.dto.EnrollmentRequest;
import com.example.hrms.features.biometric.dto.EnrollmentResponse;
import com.example.hrms.features.biometric.dto.ProfileResponse;
import com.example.hrms.features.hr.Employee;
import com.example.hrms.features.hr.EmployeeRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Biometric profile lifecycle per ERD 3.0 §4.15–4.17:
 * - at most one ACTIVE profile per employee (partial unique index)
 * - consent must be RECORDED (not withdrawn/declined) before enroll/verify
 * - every lifecycle change writes biometric_profile_history (no embeddings)
 * - revoke keeps the row (soft), purge deletes ciphertext only after revoke
 */
@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BiometricService {

    public static final String POLICY_VERSION = "1.0";
    private final AdminAuditLogService audit;

    BiometricConsentRepository consentRepository;
    EmployeeBiometricProfileRepository profileRepository;
    BiometricProfileHistoryRepository historyRepository;
    BiometricCryptoService cryptoService;
    PythonFaceServiceClient pythonFaceServiceClient;
    EmployeeRepository employeeRepository;

    // ==================== consent ====================

    @Transactional
    public ConsentResponse recordConsent(UUID employeeId, ConsentRequest request) {
        lockEmployee(employeeId);
        BiometricConsent consent = BiometricConsent.builder()
                .consentId(UUID.randomUUID())
                .employeeId(employeeId)
                .purpose(request.getPurpose() != null ? request.getPurpose() : "attendance_checkin")
                .policyVersion(POLICY_VERSION)
                .consentStatus("RECORDED")
                .consentedAt(Instant.now())
                .recordedAt(Instant.now())
                .build();
        return toConsentResponse(consentRepository.save(consent));
    }

    /**
     * Withdraw: appends a WITHDRAWN consent record (history is append-only, ERD
     * §4.16).
     */
    @Transactional
    public ConsentResponse withdrawConsent(UUID employeeId) {
        lockEmployee(employeeId);
        BiometricConsent consent = BiometricConsent.builder()
                .consentId(UUID.randomUUID())
                .employeeId(employeeId)
                .purpose("attendance_checkin")
                .policyVersion(POLICY_VERSION)
                .consentStatus("WITHDRAWN")
                .withdrawnAt(Instant.now())
                .recordedAt(Instant.now())
                .build();
        consentRepository.save(consent);
        // revoking consent invalidates any active profile
        profileRepository.findActiveProfile(employeeId)
                .ifPresent(p -> revoke(p, employeeId, "consent withdrawn"));
        return toConsentResponse(consent);
    }

    public List<ConsentResponse> myConsents(UUID employeeId) {
        return consentRepository.findByEmployeeIdOrderByRecordedAtDesc(employeeId).stream()
                .map(this::toConsentResponse).collect(Collectors.toList());
    }

    public boolean hasValidConsent(UUID employeeId) {
        List<BiometricConsent> history = consentRepository.findByEmployeeIdOrderByRecordedAtDesc(employeeId);
        if (history.isEmpty())
            return false;
        return "RECORDED".equals(history.get(0).getConsentStatus());
    }

    // ==================== enrollment ====================

    /**
     * Enroll or replace the employee's face embedding.
     * Embedding arrives Base64-encoded; stored AES-256-GCM encrypted.
     */
    @Transactional
    public EnrollmentResponse enroll(UUID employeeId, EnrollmentRequest request) {
        lockEmployee(employeeId);
        if (!hasValidConsent(employeeId))
            throw new AppException(ErrorCode.BIOMETRIC_CONSENT_REQUIRED);

        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(request.getEmbeddingBase64());
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.BIOMETRIC_EMBEDDING_INVALID);
        }
        if (request.getDimension() == null || request.getDimension() <= 0
                || raw.length != request.getDimension() * 4) { // float32 LE per dimension
            throw new AppException(ErrorCode.BIOMETRIC_EMBEDDING_INVALID);
        }
        if (request.getModelVersion() == null || request.getModelVersion().isBlank()) {
            throw new AppException(ErrorCode.BIOMETRIC_EMBEDDING_INVALID);
        }

        // replace flow: revoke existing active profile first; flush so the
        // partial-unique (employee_id WHERE status='ACTIVE') sees the UPDATE
        // before the new INSERT (Hibernate orders inserts before updates).
        var existing = profileRepository.findActiveProfile(employeeId);
        boolean replaced = existing.isPresent();
        if (replaced) {
            var p = existing.get();
            p.setStatus("REPLACED");
            p.setRevokedAt(Instant.now());
            profileRepository.saveAndFlush(p);
        }

        byte[] ciphertext = cryptoService.encrypt(raw);
        EmployeeBiometricProfile profile = EmployeeBiometricProfile.builder()
                .profileId(UUID.randomUUID())
                .employeeId(employeeId)
                .embeddingCiphertext(ciphertext)
                .encryptionKeyVersion(cryptoService.keyVersion())
                .embeddingDimension(request.getDimension())
                .modelVersion(request.getModelVersion())
                .status("ACTIVE")
                .enrolledAt(Instant.now())
                .build();
        profile = profileRepository.save(profile);

        historyRepository.save(BiometricProfileHistory.builder()
                .historyId(UUID.randomUUID())
                .profileId(profile.getProfileId())
                .employeeId(employeeId)
                .action(replaced ? "REPLACED" : "ENROLLED")
                .performedBy(employeeId)
                .reason(replaced ? "re-enrollment" : null)
                .performedAt(Instant.now())
                .build());

        return EnrollmentResponse.builder()
                .profileId(profile.getProfileId().toString())
                .status(profile.getStatus())
                .enrolledAt(profile.getEnrolledAt())
                .replaced(replaced)
                .build();
    }

    /**
     * M5.2 image-based enrollment: validates employee status, consent, MIME/size,
     * delegates CV extraction to Python, then encrypts embedding with AES-256-GCM.
     */
    @Transactional
    public EnrollmentResponse enrollImage(
            UUID employeeId,
            byte[] imageBytes,
            String mimeType,
            String filename,
            boolean requireLiveness) {
        var employeeStatus = employeeRepository.findStatusById(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (!"ACTIVE".equals(employeeStatus)) {
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (!hasValidConsent(employeeId)) {
            throw new AppException(ErrorCode.BIOMETRIC_CONSENT_REQUIRED);
        }
        if (imageBytes == null || imageBytes.length == 0) {
            throw new AppException(ErrorCode.FACE_IMAGE_INVALID);
        }
        if (imageBytes.length > 5 * 1024 * 1024) {
            throw new AppException(ErrorCode.FACE_IMAGE_TOO_LARGE);
        }
        String normalizedMime = mimeType == null ? "" : mimeType.split(";")[0].trim().toLowerCase();
        if (!"image/jpeg".equals(normalizedMime) && !"image/png".equals(normalizedMime)) {
            throw new AppException(ErrorCode.FACE_IMAGE_INVALID);
        }

        var remote = pythonFaceServiceClient.enrollImage(
                imageBytes, normalizedMime, filename, requireLiveness, UUID.randomUUID().toString());
        if (!remote.success() || remote.embedding() == null || remote.embedding().isEmpty()) {
            throw mapEnrollFailure(remote.failureReason());
        }

        // Lock after the remote call and recheck consent before persisting the embedding.
        var lockedEmployee = lockEmployee(employeeId);
        if (!"ACTIVE".equals(lockedEmployee.getStatus())) {
            throw new AppException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (!hasValidConsent(employeeId)) {
            throw new AppException(ErrorCode.BIOMETRIC_CONSENT_REQUIRED);
        }

        byte[] raw = new byte[remote.embedding().size() * 4];
        try {
            ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            for (Float v : remote.embedding()) {
                buf.putFloat(v);
            }
            var existing = profileRepository.findActiveProfile(employeeId);
            boolean replaced = existing.isPresent();
            if (replaced) {
                var p = existing.get();
                p.setStatus("REPLACED");
                p.setRevokedAt(Instant.now());
                profileRepository.saveAndFlush(p);
            }

            byte[] ciphertext = cryptoService.encrypt(raw);
            EmployeeBiometricProfile profile = EmployeeBiometricProfile.builder()
                    .profileId(UUID.randomUUID())
                    .employeeId(employeeId)
                    .embeddingCiphertext(ciphertext)
                    .encryptionKeyVersion(cryptoService.keyVersion())
                    .embeddingDimension(remote.embeddingDimension())
                    .modelVersion(remote.modelVersion())
                    .status("ACTIVE")
                    .enrolledAt(Instant.now())
                    .build();
            profile = profileRepository.save(profile);

            historyRepository.save(BiometricProfileHistory.builder()
                    .historyId(UUID.randomUUID())
                    .profileId(profile.getProfileId())
                    .employeeId(employeeId)
                    .action(replaced ? "REPLACED" : "ENROLLED")
                    .performedBy(employeeId)
                    .reason(replaced ? "re-enrollment" : null)
                    .performedAt(Instant.now())
                    .build());

            return EnrollmentResponse.builder()
                    .profileId(profile.getProfileId().toString())
                    .status(profile.getStatus())
                    .enrolledAt(profile.getEnrolledAt())
                    .replaced(replaced)
                    .build();
        } finally {
            Arrays.fill(raw, (byte) 0);
        }
    }

    private AppException mapEnrollFailure(String reason) {
        if (reason == null) {
            return new AppException(ErrorCode.FACE_QUALITY_FAILED);
        }
        return switch (reason) {
            case "FACE_NOT_DETECTED" -> new AppException(ErrorCode.FACE_NOT_DETECTED);
            case "MULTIPLE_FACES" -> new AppException(ErrorCode.MULTIPLE_FACES);
            case "LIVENESS_FAILED" -> new AppException(ErrorCode.LIVENESS_FAILED);
            case "LIVENESS_NOT_IMPLEMENTED" -> new AppException(ErrorCode.FACE_NOT_IMPLEMENTED);
            default -> new AppException(ErrorCode.FACE_QUALITY_FAILED);
        };
    }

    public ProfileResponse myProfile(UUID employeeId) {
        var p = profileRepository.findActiveProfile(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND));
        return ProfileResponse.builder()
                .profileId(p.getProfileId().toString())
                .status(p.getStatus())
                .encryptionKeyVersion(p.getEncryptionKeyVersion())
                .embeddingDimension(p.getEmbeddingDimension())
                .modelVersion(p.getModelVersion())
                .enrolledAt(p.getEnrolledAt())
                .expiresAt(p.getExpiresAt())
                .revokedAt(p.getRevokedAt())
                .build();
    }

    @Transactional
    public void revokeProfile(UUID employeeId, String profileId, String reason) {
        lockEmployee(employeeId);
        EmployeeBiometricProfile p = profileRepository.findById(UUID.fromString(profileId))
                .orElseThrow(() -> new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND));
        if (!p.getEmployeeId().equals(employeeId))
            throw new AppException(ErrorCode.FORBIDDEN);
        if (!"ACTIVE".equals(p.getStatus()))
            throw new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_ACTIVE);
        revoke(p, employeeId, reason);
    }

    /**
     * Purge: ERD §6.2 — revoke first, then delete ciphertext. The profile row
     * is kept as a tombstone; history rows (no embeddings) are retained for audit.
     */
    @Transactional
    public void purgeProfile(UUID employeeId, String profileId) {
        lockEmployee(employeeId);
        EmployeeBiometricProfile p = profileRepository.findById(UUID.fromString(profileId))
                .orElseThrow(() -> new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND));
        if (!p.getEmployeeId().equals(employeeId))
            throw new AppException(ErrorCode.FORBIDDEN);
        if ("ACTIVE".equals(p.getStatus()) || "REPLACED".equals(p.getStatus()))
            throw new AppException(ErrorCode.BIOMETRIC_PROFILE_ACTIVE);
        purge(p, employeeId, "purged by owner request");
    }

    @Transactional
    public int revokeEmployeeProfile(UUID employeeId, UUID actorId, String reason) {
        lockEmployee(employeeId);
        var profile = profileRepository.findActiveProfile(employeeId);
        profile.ifPresent(p -> {
            revoke(p, actorId, reason);
            audit.record("BIOMETRIC_REVOKED", "EMPLOYEE", employeeId, "Biometric profile revoked by management",
                    java.util.Map.of("profileId", p.getProfileId()));
        });
        return profile.isPresent() ? 1 : 0;
    }

    @Transactional
    public int purgeEmployeeProfiles(UUID employeeId, UUID actorId) {
        lockEmployee(employeeId);
        if (profileRepository.findActiveProfile(employeeId).isPresent()) {
            throw new AppException(ErrorCode.BIOMETRIC_PROFILE_ACTIVE);
        }
        var profiles = profileRepository.findByEmployeeIdAndStatusIn(employeeId, List.of("REVOKED", "EXPIRED", "REPLACED"));
        profiles.forEach(profile -> purge(profile, actorId, "purged by administrator"));
        if (!profiles.isEmpty()) {
            audit.record("BIOMETRIC_PURGED", "EMPLOYEE", employeeId, "Biometric profiles purged by management",
                    java.util.Map.of("count", profiles.size()));
        }
        return profiles.size();
    }

    private Employee lockEmployee(UUID employeeId) {
        return employeeRepository.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_FOUND));
    }

    private void revoke(EmployeeBiometricProfile profile, UUID actorId, String reason) {
        profile.setStatus("REVOKED");
        profile.setRevokedAt(Instant.now());
        recordProfileAction(profile, actorId, "REVOKED", reason);
    }

    private void purge(EmployeeBiometricProfile profile, UUID actorId, String reason) {
        profile.purge();
        recordProfileAction(profile, actorId, "EXPIRED", reason);
    }

    private void recordProfileAction(EmployeeBiometricProfile profile, UUID actorId, String action, String reason) {
        historyRepository.save(BiometricProfileHistory.builder()
                .historyId(UUID.randomUUID())
                .profileId(profile.getProfileId())
                .employeeId(profile.getEmployeeId())
                .action(action)
                .performedBy(actorId)
                .reason(reason)
                .performedAt(Instant.now())
                .build());
    }

    // ==================== helpers ====================

    private ConsentResponse toConsentResponse(BiometricConsent c) {
        return ConsentResponse.builder()
                .consentId(c.getConsentId().toString())
                .purpose(c.getPurpose())
                .policyVersion(c.getPolicyVersion())
                .consentStatus(c.getConsentStatus())
                .consentedAt(c.getConsentedAt())
                .withdrawnAt(c.getWithdrawnAt())
                .recordedAt(c.getRecordedAt())
                .build();
    }
}
