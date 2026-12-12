package com.javadaba.platform.secrets;

/** Thrown by {@link SecretBoxService#encrypt(String)}/{@link SecretBoxService#decrypt(String)}
 *  when {@code javadaba.secrets.master-key} (env {@code JAVADABA_SECRETS_MASTER_KEY}) is unset —
 *  same fail-explicit pattern as the AI providers and Stripe (empty by default, 503 until
 *  configured, never a silent no-op). Inbound adapters map this to 503. */
public class SecretBoxNotConfiguredException extends RuntimeException {
    public SecretBoxNotConfiguredException() {
        super("Secrets master key not configured (JAVADABA_SECRETS_MASTER_KEY)");
    }
}
