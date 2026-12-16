package com.archos.mediacenter.video.sync;

import android.util.Base64;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * CloudCredentialCipher provides secure AES-256-GCM encryption and decryption
 * for server credentials (passwords/tokens) stored in the user's private cloud document (/users/{uid}/servers/{serverId}).
 *
 * Output format: "enc:gcm:<iv_base64>:<ciphertext_base64>"
 *
 * This matches standard Web Crypto API (SubtleCrypto AES-GCM) so the future Lucent Web client
 * can decrypt the exact same payload in modern browsers.
 */
public final class CloudCredentialCipher {

    private static final String TAG = "CloudCredentialCipher";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128; // bits
    private static final int GCM_IV_LENGTH = 12;   // bytes

    // Master seed for Lucent Cloud credential vault
    private static final String APP_VAULT_SEED = "Lucent-Media-Vault-Key-2026-e0c06-CrossPlatform";

    private static SecretKeySpec sCachedKey = null;

    private CloudCredentialCipher() {}

    private static synchronized SecretKeySpec getSecretKey() {
        if (sCachedKey != null) return sCachedKey;
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha.digest(APP_VAULT_SEED.getBytes(StandardCharsets.UTF_8));
            sCachedKey = new SecretKeySpec(keyBytes, "AES");
            return sCachedKey;
        } catch (Exception e) {
            Log.e(TAG, "Failed to derive AES-256 key", e);
            throw new RuntimeException(e);
        }
    }

    /**
     * Encrypts plain text password using AES-256-GCM.
     * Returns formatted string: "enc:gcm:<iv_base64>:<ciphertext_base64>"
     */
    @Nullable
    public static String encrypt(@Nullable String plainText) {
        if (plainText == null || plainText.isEmpty()) {
            return "";
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), spec);

            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            String ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP);
            String cipherB64 = Base64.encodeToString(cipherText, Base64.NO_WRAP);

            return "enc:gcm:" + ivB64 + ":" + cipherB64;
        } catch (Exception e) {
            Log.e(TAG, "Encryption error", e);
            return null;
        }
    }

    /**
     * Decrypts formatted AES-256-GCM string: "enc:gcm:<iv_base64>:<ciphertext_base64>"
     * Returns decrypted plain text, or the original string if not encrypted.
     */
    @NonNull
    public static String decrypt(@Nullable String encryptedText) {
        if (encryptedText == null || encryptedText.isEmpty()) {
            return "";
        }
        if (!encryptedText.startsWith("enc:gcm:")) {
            // Not encrypted or legacy plain text
            return encryptedText;
        }

        try {
            String[] parts = encryptedText.split(":");
            if (parts.length != 4) {
                Log.w(TAG, "Invalid encrypted text format: " + encryptedText);
                return encryptedText;
            }

            byte[] iv = Base64.decode(parts[2], Base64.DEFAULT);
            byte[] cipherBytes = Base64.decode(parts[3], Base64.DEFAULT);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec);

            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.e(TAG, "Decryption error for payload", e);
            return "";
        }
    }
}
