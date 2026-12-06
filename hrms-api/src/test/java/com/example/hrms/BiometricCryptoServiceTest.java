package com.example.hrms;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.features.biometric.BiometricCryptoService;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure unit tests for AES-256-GCM embedding envelope (no Spring context).
 */
class BiometricCryptoServiceTest {

    static final String KEY_32B = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void encrypt_producesNonceCiphertextTag_andDecrypts() {
        var svc = new BiometricCryptoService(KEY_32B, "v1");
        byte[] plaintext = new byte[256];
        for (int i = 0; i < 256; i++)
            plaintext[i] = (byte) (i % 7);

        byte[] ct = svc.encrypt(plaintext);
        // 12-byte nonce + ciphertext + 16-byte tag
        assertThat(ct).hasSize(256 + 12 + 16);
        assertThat(ct).isNotEqualTo(plaintext);

        byte[] back = svc.decrypt(ct);
        assertThat(back).isEqualTo(plaintext);
    }

    @Test
    void encrypt_samePlaintextTwice_differs_randomNonce() {
        var svc = new BiometricCryptoService(KEY_32B, "v1");
        byte[] p = "same embedding bytes here".getBytes();
        byte[] c1 = svc.encrypt(p);
        byte[] c2 = svc.encrypt(p);
        assertThat(c1).isNotEqualTo(c2); // unique nonce per encryption
    }

    @Test
    void tamperedCiphertext_failsDecryption() {
        var svc = new BiometricCryptoService(KEY_32B, "v1");
        byte[] ct = svc.encrypt("secret".getBytes());
        ct[ct.length - 1] ^= 0x01; // flip a tag bit
        assertThatThrownBy(() -> svc.decrypt(ct)).isInstanceOf(AppException.class);
    }

    @Test
    void missingKey_throwsConfigError() {
        assertThatThrownBy(() -> new BiometricCryptoService("not-base64!!", "v1").encrypt(new byte[8]))
                .isInstanceOf(AppException.class);
    }

    @Test
    void shortKey_throwsConfigError() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        var svc = new BiometricCryptoService(shortKey, "v1");
        assertThatThrownBy(() -> svc.encrypt(new byte[8])).isInstanceOf(AppException.class);
    }
}
