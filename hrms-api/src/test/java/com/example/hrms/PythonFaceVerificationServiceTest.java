package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.example.hrms.features.biometric.*;
import com.example.hrms.features.biometric.PythonFaceServiceClient.*;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Unit tests for M5.2 PythonFaceVerificationService (mocked PythonFaceServiceClient).
 * Marked explicitly as unit tests; never substitutes for live E2E verification.
 */
class PythonFaceVerificationServiceTest {

    private EmployeeBiometricProfile activeProfile(UUID empId, BiometricCryptoService crypto) {
        byte[] raw = new byte[128 * 4];
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(1.0f);
        return EmployeeBiometricProfile.builder()
                .profileId(UUID.randomUUID())
                .employeeId(empId)
                .embeddingCiphertext(crypto.encrypt(raw))
                .encryptionKeyVersion("v1")
                .embeddingDimension(128)
                .modelVersion("sface-2021dec")
                .status("ACTIVE")
                .enrolledAt(Instant.now())
                .build();
    }

    private BiometricCryptoService crypto() {
        return new BiometricCryptoService("AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA=", "v1");
    }

    private PythonFaceServiceClient configuredClient() {
        var client = Mockito.mock(PythonFaceServiceClient.class);
        when(client.isConfigured()).thenReturn(true);
        return client;
    }

    @Test
    void verifyImage_match_returnsMatchWithScore() {
        UUID empId = UUID.randomUUID();
        var crypto = crypto();
        var repo = Mockito.mock(EmployeeBiometricProfileRepository.class);
        var client = configuredClient();

        when(repo.findActiveProfile(empId)).thenReturn(Optional.of(activeProfile(empId, crypto)));
        when(client.verifyImage(any(), any(), any(), eq("sface-2021dec"), eq(false), any()))
                .thenReturn(new VerifyResponse(true, true, true, "NOT_RUN", true, 0.91f, "sface-cosine-v1", "sface-2021dec", 25.0, null));

        var service = new PythonFaceVerificationService(repo, crypto, client);
        var result = service.verifyImage(empId, new byte[] { 1, 2, 3 }, "image/jpeg", false, "req-1");

        assertThat(result.status()).isEqualTo(FaceVerificationService.Status.MATCH);
        assertThat(result.score()).isEqualTo(0.91f);
    }

    @Test
    void verifyImage_mismatch_returnsNoMatch() {
        UUID empId = UUID.randomUUID();
        var crypto = crypto();
        var repo = Mockito.mock(EmployeeBiometricProfileRepository.class);
        var client = configuredClient();

        when(repo.findActiveProfile(empId)).thenReturn(Optional.of(activeProfile(empId, crypto)));
        when(client.verifyImage(any(), any(), any(), eq("sface-2021dec"), eq(false), any()))
                .thenReturn(new VerifyResponse(true, true, true, "NOT_RUN", false, 0.12f, "sface-cosine-v1", "sface-2021dec", 20.0, "FACE_MISMATCH"));

        var service = new PythonFaceVerificationService(repo, crypto, client);
        var result = service.verifyImage(empId, new byte[] { 1, 2, 3 }, "image/jpeg", false, "req-2");

        assertThat(result.status()).isEqualTo(FaceVerificationService.Status.NO_MATCH);
        assertThat(result.score()).isEqualTo(0.12f);
    }

    @Test
    void verifyImage_livenessNotImplemented_returnsNotImplemented() {
        UUID empId = UUID.randomUUID();
        var crypto = crypto();
        var repo = Mockito.mock(EmployeeBiometricProfileRepository.class);
        var client = configuredClient();

        when(repo.findActiveProfile(empId)).thenReturn(Optional.of(activeProfile(empId, crypto)));
        when(client.verifyImage(any(), any(), any(), eq("sface-2021dec"), eq(true), any()))
                .thenReturn(new VerifyResponse(true, true, false, "NOT_IMPLEMENTED", false, null, "sface-cosine-v1", "sface-2021dec", 15.0, "LIVENESS_NOT_IMPLEMENTED"));

        var service = new PythonFaceVerificationService(repo, crypto, client);
        var result = service.verifyImage(empId, new byte[] { 1, 2, 3 }, "image/jpeg", true, "req-3");

        assertThat(result.status()).isEqualTo(FaceVerificationService.Status.NOT_IMPLEMENTED);
    }

    @Test
    void verifyImage_unavailable_returnsUnavailable() {
        UUID empId = UUID.randomUUID();
        var crypto = crypto();
        var repo = Mockito.mock(EmployeeBiometricProfileRepository.class);
        var client = configuredClient();

        when(repo.findActiveProfile(empId)).thenReturn(Optional.of(activeProfile(empId, crypto)));
        when(client.verifyImage(any(), any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE));

        var service = new PythonFaceVerificationService(repo, crypto, client);
        var result = service.verifyImage(empId, new byte[] { 1, 2, 3 }, "image/jpeg", false, "req-4");

        assertThat(result.status()).isEqualTo(FaceVerificationService.Status.UNAVAILABLE);
    }

    @Test
    void verifyImage_missingProfile_throwsBiometricProfileNotFound() {
        UUID empId = UUID.randomUUID();
        var repo = Mockito.mock(EmployeeBiometricProfileRepository.class);
        var client = configuredClient();
        when(repo.findActiveProfile(empId)).thenReturn(Optional.empty());

        var service = new PythonFaceVerificationService(repo, crypto(), client);
        assertThatThrownBy(() -> service.verifyImage(empId, new byte[] { 1, 2, 3 }, "image/jpeg", false, "req-5"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND);
    }
}
