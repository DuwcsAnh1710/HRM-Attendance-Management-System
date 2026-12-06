package com.example.hrms.features.biometric;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.UUID;

/**
 * M5.2 implementation: delegates 1:1 face verification (quality, liveness,
 * embedding extraction, and cosine similarity) to the internal Python Face Service.
 * Reference embeddings are decrypted in memory only for the duration of the call.
 */
@Service
@Primary
@RequiredArgsConstructor
@Slf4j
public class PythonFaceVerificationService implements FaceVerificationService {

    private final EmployeeBiometricProfileRepository profileRepository;
    private final BiometricCryptoService cryptoService;
    private final PythonFaceServiceClient pythonClient;

    @Override
    public boolean isAvailable() {
        return pythonClient.isHealthy();
    }

    @Override
    public Result verify(UUID employeeId, float[] candidateEmbedding) {
        return new Result(
                Status.NOT_IMPLEMENTED,
                null,
                "python-m5.2",
                "Raw client embeddings are not accepted when M5.2 image verification is active");
    }

    @Override
    public Result verifyImage(
            UUID employeeId,
            byte[] probeImage,
            String mimeType,
            boolean requireLiveness,
            String requestId) {
        if (!pythonClient.isConfigured()) {
            return new Result(Status.NOT_IMPLEMENTED, null, "placeholder", "Face service not integrated yet");
        }
        EmployeeBiometricProfile profile = profileRepository.findActiveProfile(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.BIOMETRIC_PROFILE_NOT_FOUND));

        byte[] plaintextBytes = null;
        float[] refEmbedding = null;
        try {
            plaintextBytes = cryptoService.decrypt(profile.getEmbeddingCiphertext());
            refEmbedding = toFloatArray(plaintextBytes);

            var remote = pythonClient.verifyImage(
                    probeImage,
                    mimeType,
                    refEmbedding,
                    profile.getModelVersion(),
                    requireLiveness,
                    requestId);

            if (!remote.faceDetected() || !remote.qualityPassed()) {
                return new Result(Status.QUALITY_FAILED, null, remote.modelVersion(), remote.failureReason());
            }
            if (!remote.livenessPassed()) {
                if ("NOT_IMPLEMENTED".equals(remote.livenessStatus())) {
                    return new Result(Status.NOT_IMPLEMENTED, null, remote.modelVersion(), remote.failureReason());
                }
                return new Result(Status.LIVENESS_FAILED, null, remote.modelVersion(), remote.failureReason());
            }
            if (remote.matchResult()) {
                return new Result(Status.MATCH, remote.similarityScore(), remote.modelVersion(), null);
            }
            return new Result(Status.NO_MATCH, remote.similarityScore(), remote.modelVersion(), remote.failureReason());
        } catch (AppException e) {
            if (e.getErrorCode() == ErrorCode.MODEL_VERSION_MISMATCH) {
                return new Result(Status.MODEL_MISMATCH, null, profile.getModelVersion(), e.getMessage());
            }
            if (e.getErrorCode() == ErrorCode.FACE_SERVICE_UNAVAILABLE) {
                return new Result(Status.UNAVAILABLE, null, profile.getModelVersion(), e.getMessage());
            }
            if (e.getErrorCode() == ErrorCode.FACE_NOT_IMPLEMENTED) {
                return new Result(Status.NOT_IMPLEMENTED, null, profile.getModelVersion(), e.getMessage());
            }
            if (e.getErrorCode() == ErrorCode.FACE_NOT_DETECTED
                    || e.getErrorCode() == ErrorCode.MULTIPLE_FACES
                    || e.getErrorCode() == ErrorCode.FACE_QUALITY_FAILED
                    || e.getErrorCode() == ErrorCode.FACE_IMAGE_INVALID
                    || e.getErrorCode() == ErrorCode.FACE_IMAGE_TOO_LARGE) {
                return new Result(Status.QUALITY_FAILED, null, profile.getModelVersion(), e.getMessage());
            }
            if (e.getErrorCode() == ErrorCode.LIVENESS_FAILED) {
                return new Result(Status.LIVENESS_FAILED, null, profile.getModelVersion(), e.getMessage());
            }
            throw e;
        } finally {
            if (plaintextBytes != null) {
                Arrays.fill(plaintextBytes, (byte) 0);
            }
            if (refEmbedding != null) {
                Arrays.fill(refEmbedding, 0.0f);
            }
        }
    }

    private float[] toFloatArray(byte[] bytes) {
        if (bytes.length == 0 || bytes.length % 4 != 0) {
            throw new AppException(ErrorCode.BIOMETRIC_EMBEDDING_INVALID);
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] vec = new float[bytes.length / 4];
        for (int i = 0; i < vec.length; i++) {
            vec[i] = buf.getFloat();
        }
        return vec;
    }
}
