package com.javadaba.platform.secrets;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretBoxServiceTest {

    private static String randomBase64Key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    private static SecretBoxService configured() {
        return new SecretBoxService(Optional.of(randomBase64Key()));
    }

    private static SecretBoxService unconfigured() {
        return new SecretBoxService(Optional.empty());
    }

    @Test
    void roundTripsPlaintext() {
        SecretBoxService secretBox = configured();

        String encrypted = secretBox.encrypt("super-secret-oauth-token");

        assertThat(encrypted).startsWith("v1:");
        assertThat(secretBox.decrypt(encrypted)).isEqualTo("super-secret-oauth-token");
    }

    @Test
    void ciphertextNeverContainsThePlaintext() {
        SecretBoxService secretBox = configured();

        String encrypted = secretBox.encrypt("super-secret-oauth-token");

        assertThat(encrypted).doesNotContain("super-secret-oauth-token");
    }

    @Test
    void twoEncryptionsOfTheSamePlaintextDifferByIv() {
        SecretBoxService secretBox = configured();

        String first = secretBox.encrypt("same-value");
        String second = secretBox.encrypt("same-value");

        assertThat(first).isNotEqualTo(second);
        assertThat(secretBox.decrypt(first)).isEqualTo(secretBox.decrypt(second)).isEqualTo("same-value");
    }

    @Test
    void unconfiguredServiceIsNotConfigured() {
        assertThat(unconfigured().isConfigured()).isFalse();
    }

    @Test
    void blankKeyIsAlsoTreatedAsUnconfigured() {
        assertThat(new SecretBoxService(Optional.of("   ")).isConfigured()).isFalse();
    }

    @Test
    void unconfiguredServiceRejectsEncrypt() {
        SecretBoxService secretBox = unconfigured();

        assertThatThrownBy(() -> secretBox.encrypt("x")).isInstanceOf(SecretBoxNotConfiguredException.class);
    }

    @Test
    void unconfiguredServiceRejectsDecrypt() {
        SecretBoxService secretBox = unconfigured();

        assertThatThrownBy(() -> secretBox.decrypt("v1:aa:bb")).isInstanceOf(SecretBoxNotConfiguredException.class);
    }

    @Test
    void rejectsMalformedPayload() {
        SecretBoxService secretBox = configured();

        assertThatThrownBy(() -> secretBox.decrypt("not-a-secretbox-payload"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
