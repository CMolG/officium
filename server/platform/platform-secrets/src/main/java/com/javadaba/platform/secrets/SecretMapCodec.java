package com.javadaba.platform.secrets;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Map;

/**
 * Encrypts a flat {@code Map<String,String>} (provider config, channel credentials, ...) to
 * SecretBox ciphertext and back: the JSON step and the SecretBox step, written once. Stored format
 * is SecretBox {@code v1} over the map's JSON string.
 *
 * <p>A JSON failure never carries a cause or the offending text: Jackson's messages can quote their
 * input, and on decrypt that input is the secret. SecretBox's own exceptions pass through unchanged.
 */
@ApplicationScoped
public class SecretMapCodec {

    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {
    };

    private final SecretBoxService secretBox;
    private final ObjectMapper objectMapper;

    public SecretMapCodec(SecretBoxService secretBox, ObjectMapper objectMapper) {
        this.secretBox = secretBox;
        this.objectMapper = objectMapper;
    }

    public String encrypt(Map<String, String> values) {
        String json;
        try {
            json = objectMapper.writeValueAsString(values == null ? Map.of() : values);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Could not serialize the secret map.");
        }
        return secretBox.encrypt(json);
    }

    public Map<String, String> decrypt(String ciphertext) {
        String json = secretBox.decrypt(ciphertext);
        try {
            return objectMapper.readValue(json, STRING_MAP);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Could not read the decrypted secret map.");
        }
    }
}
