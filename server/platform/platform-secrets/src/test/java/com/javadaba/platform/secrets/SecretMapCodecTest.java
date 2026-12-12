package com.javadaba.platform.secrets;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretMapCodecTest {

    // base64 of "0123456789abcdef0123456789abcdef", the key notify's tests use.
    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    // Written by the pre-refactor ProviderConfigCodec / ConnectionCredentialsCodec format.
    private static final String STORED_NOTIFY = "v1:fEILla+lxo7zJdPV:Aye/WkVAXX9yIINAQ1HbHsP1kPScMfkiALk3nYAASL6ksGNZcI2nSqnWe8Xlka+/F+BqfTdJ3+gG";
    private static final String STORED_SOCIAL = "v1:EwXteemsWBqKGbZn:V0t6JPpn0xYCDQ2ll59jvCMn0NJkcH3oHHlOzoGzWhzAbVrjQebVNjm7iGnoVIX5LBOx0cI=";

    private final SecretBoxService box = new SecretBoxService(Optional.of(KEY));
    private final SecretMapCodec codec = new SecretMapCodec(box, new ObjectMapper());

    @Test
    void roundTripsAMap() {
        Map<String, String> map = Map.of("apiKey", "s3cret", "region", "eu");

        assertThat(codec.decrypt(codec.encrypt(map))).isEqualTo(map);
    }

    @Test
    void nullEncryptsAsAnEmptyMap() {
        assertThat(codec.decrypt(codec.encrypt(null))).isEmpty();
    }

    @Test
    void ciphertextWrittenByTheOldCodecsStillDecrypts() {
        assertThat(codec.decrypt(STORED_NOTIFY))
                .isEqualTo(Map.of("botToken", "123:abc", "chatId", "-100200"));
        assertThat(codec.decrypt(STORED_SOCIAL)).isEqualTo(Map.of("pageAccessToken", "EAAB-page-token"));
    }

    @Test
    void aDecryptErrorNeverCarriesThePlaintext() {
        String ciphertext = box.encrypt("not-json-TOP-SECRET");

        assertThatThrownBy(() -> codec.decrypt(ciphertext))
                .isInstanceOf(IllegalArgumentException.class)
                .hasNoCause()
                .message().doesNotContain("TOP-SECRET");
    }

    @Test
    void anUnconfiguredBoxPassesItsOwnExceptionThrough() {
        SecretMapCodec unconfigured = new SecretMapCodec(new SecretBoxService(Optional.empty()), new ObjectMapper());

        assertThatThrownBy(() -> unconfigured.encrypt(Map.of("a", "b")))
                .isInstanceOf(SecretBoxNotConfiguredException.class);
        assertThatThrownBy(() -> unconfigured.decrypt(STORED_NOTIFY))
                .isInstanceOf(SecretBoxNotConfiguredException.class);
    }
}
