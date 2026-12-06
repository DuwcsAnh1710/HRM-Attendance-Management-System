package com.example.hrms;

import com.example.hrms.features.biometric.FaceVerificationPlaceholder;
import com.example.hrms.features.biometric.FaceVerificationService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * M5.1 contract: the placeholder must NEVER report a match — verification
 * is rejected until the real face service (M5.2) is integrated.
 */
class FaceVerificationPlaceholderTest {

    @Test
    void placeholder_alwaysReturnsNotImplemented() {
        var svc = new FaceVerificationPlaceholder();
        var result = svc.verify(UUID.randomUUID(), new float[] { 0.1f, 0.2f });
        assertThat(result.status()).isEqualTo(FaceVerificationService.Status.NOT_IMPLEMENTED);
        assertThat(result.score()).isNull();
    }

    @Test
    void placeholder_neverReturnsMatch_evenWithPerfectInput() {
        var svc = new FaceVerificationPlaceholder();
        float[] perfect = new float[64];
        for (int i = 0; i < 64; i++)
            perfect[i] = 1.0f;
        assertThat(svc.verify(UUID.randomUUID(), perfect).status())
                .isNotEqualTo(FaceVerificationService.Status.MATCH);
    }
}
