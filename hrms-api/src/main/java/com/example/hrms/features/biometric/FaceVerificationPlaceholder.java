package com.example.hrms.features.biometric;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * M5.1 placeholder: no AI model is integrated yet. Every verification
 * attempt returns NOT_IMPLEMENTED — callers must reject the punch.
 * When M5.2's Python Face Service is ready, replace this class with a
 * remote-client implementation behind the same interface.
 */
@Service
@Slf4j
public class FaceVerificationPlaceholder implements FaceVerificationService {

    @Value("${app.biometric.face-service-url:}")
    String faceServiceUrl;

    @Override
    public Result verify(UUID employeeId, float[] candidateEmbedding) {
        log.debug("Face verification requested but no implementation is configured (employee={})", employeeId);
        return new Result(Status.NOT_IMPLEMENTED, null, "placeholder", "Face service not integrated yet");
    }
}
