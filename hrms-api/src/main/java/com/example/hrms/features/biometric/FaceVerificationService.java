package com.example.hrms.features.biometric;

import java.util.UUID;

/**
 * 1:1 face verification abstraction.
 *
 * Contract (per ERD 3.0 rules 1 & 8):
 * - the caller has already authenticated the employee; verification compares
 * the presented embedding ONLY with that employee's own active profile.
 * - implementors must never log the embedding or the stored ciphertext.
 *
 * M5.1: only the placeholder implementation exists — it always returns
 * NOT_IMPLEMENTED so any punch requiring face verification is rejected
 * rather than silently passing. M5.2 replaces the implementation with the
 * Python Face Service without touching the attendance business flow.
 */
public interface FaceVerificationService {

    enum Status {
        MATCH, NO_MATCH, QUALITY_FAILED, LIVENESS_FAILED, MODEL_MISMATCH, NOT_IMPLEMENTED, UNAVAILABLE
    }

    /**
     * @param employeeId         authenticated employee (from JWT subject)
     * @param candidateEmbedding raw embedding produced by the client capture flow
     * @return verification outcome; NEVER logs embeddings
     */
    Result verify(UUID employeeId, float[] candidateEmbedding);

    /**
     * M5.2 image-based 1:1 verification: Spring Boot decrypts the employee's
     * reference embedding in memory and delegates CV + liveness + matching to Python.
     */
    default Result verifyImage(
            UUID employeeId,
            byte[] probeImage,
            String mimeType,
            boolean requireLiveness,
            String requestId) {
        return new Result(Status.NOT_IMPLEMENTED, null, "placeholder", "Face service not integrated yet");
    }

    /** Whether a real face verification service (M5.2) is configured and available. */
    default boolean isAvailable() {
        return false;
    }

    record Result(Status status, Float score, String modelVersion, String detail) {
    }
}
