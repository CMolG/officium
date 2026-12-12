package com.javadaba.platform.secrets;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * The ONE shared "encrypt a secret at rest" piece for javadaba-api (decision 8,
 * {@code doc://history/plans/programa/2026-07-05-looproduct-contexto-api} Task 7 — supersedes that
 * plan's older "pgcrypto" text). AES-256-GCM, key from an env-configured master key (base64,
 * 32 raw bytes), version-prefixed ciphertext so a future key-rotation/algorithm change can tell
 * old and new ciphertexts apart without a migration:
 *
 * <pre>"v1:" + base64(12-byte random IV) + ":" + base64(ciphertext‖16-byte GCM tag)</pre>
 *
 * <p>First consumer: the {@code marketing} context's ads-provider credentials
 * (Task 7). Intended reuse: #15 (notify), #16 (mail), #17 (dbaas), #18 (social) — see
 * {@code doc://history/plans/programa/readme} decision "SecretBox" under Fase 5. Placed in its own
 * {@code platform/platform-secrets} module (not {@code platform-domain-shared}, which stays
 * framework-free with zero CDI/crypto dependencies) so any context's infrastructure module can
 * depend on it without pulling in domain-shared's unrelated value objects.
 */
@ApplicationScoped
public class SecretBoxService {

    private static final String VERSION_PREFIX = "v1:";
    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    // Optional<String>, NOT a plain String with defaultValue="": Quarkus's build-time config
    // validation (ConfigRecorder#validateConfigProperties) fails the whole app's boot with a
    // ConfigurationException ("... which the Converter considered to be null") for a
    // non-Optional String @ConfigProperty that resolves to an empty string — i.e. exactly the
    // "not configured yet" default state this service is meant to support. Found by
    // AutomaticPageResourceTest (Task 8) booting without the marketing context's own AI key set
    // (a key that no longer exists: JDB-013 moved that context onto the platform plan pool), which
    // exposed the same landmine here since both used the plain-String-with-empty-default pattern.
    public SecretBoxService(@ConfigProperty(name = "javadaba.secrets.master-key") Optional<String> base64Key) {
        this.key = base64Key.filter(k -> !k.isBlank()).map(k -> Base64.getDecoder().decode(k)).orElse(null);
    }

    public boolean isConfigured() {
        return key != null;
    }

    public String encrypt(String plaintext) {
        requireConfigured();
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(iv) + ":"
                    + Base64.getEncoder().encodeToString(ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt secret", ex);
        }
    }

    public String decrypt(String encoded) {
        requireConfigured();
        if (encoded == null || !encoded.startsWith(VERSION_PREFIX)) {
            throw new IllegalArgumentException("Unsupported or malformed SecretBox payload");
        }
        String[] parts = encoded.substring(VERSION_PREFIX.length()).split(":", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Malformed SecretBox payload");
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[0]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[1]);
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to decrypt secret", ex);
        }
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new SecretBoxNotConfiguredException();
        }
    }
}
