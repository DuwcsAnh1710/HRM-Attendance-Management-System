package com.example.hrms.features.biometric;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM envelope for face embeddings.
 *
 * Ciphertext layout stored in employee_biometric_profiles.embedding_ciphertext:
 * [12-byte nonce][ciphertext||16-byte GCM tag]
 * The nonce is random per encryption (never reused with the same key).
 * Key material comes from BIOMETRIC_ENC_KEY (base64, 32 bytes) — never logged.
 */
@Service
@Slf4j
public class BiometricCryptoService {

    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    String base64Key;
    String keyVersion;

    public BiometricCryptoService(@Value("${app.biometric.encryption-key}") String base64Key,
            @Value("${app.biometric.key-version}") String keyVersion) {
        this.base64Key = base64Key;
        this.keyVersion = keyVersion;
    }

    public String keyVersion() {
        return keyVersion;
    }

    private SecretKey key() {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            log.error("BIOMETRIC_ENC_KEY is not valid base64");
            throw new AppException(ErrorCode.BIOMETRIC_CONFIG_ERROR);
        }
        if (raw.length != 32) {
            log.error("BIOMETRIC_ENC_KEY must decode to 32 bytes (256-bit)");
            throw new AppException(ErrorCode.BIOMETRIC_CONFIG_ERROR);
        }
        return new SecretKeySpec(raw, "AES");
    }

    public byte[] encrypt(byte[] plaintext) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            new SecureRandom().nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, nonce));
            byte[] ct = cipher.doFinal(plaintext);
            return ByteBuffer.allocate(NONCE_BYTES + ct.length).put(nonce).put(ct).array();
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Embedding encryption failed");
            throw new AppException(ErrorCode.BIOMETRIC_CRYPTO_ERROR);
        }
    }

    public byte[] decrypt(byte[] stored) {
        try {
            ByteBuffer buf = ByteBuffer.wrap(stored);
            byte[] nonce = new byte[NONCE_BYTES];
            buf.get(nonce);
            byte[] ct = new byte[buf.remaining()];
            buf.get(ct);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, nonce));
            return cipher.doFinal(ct);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Embedding decryption failed");
            throw new AppException(ErrorCode.BIOMETRIC_CRYPTO_ERROR);
        }
    }
}
