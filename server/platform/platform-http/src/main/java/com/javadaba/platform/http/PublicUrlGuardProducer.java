package com.javadaba.platform.http;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * The one {@link PublicUrlGuard} of the application. {@code javadaba.net.allow-non-public-targets}
 * (false by default) opens non-public targets for local fakes; {@code ProductionSecurityValidator}
 * aborts a {@code prod} boot that sets it.
 */
public class PublicUrlGuardProducer {

    @Produces
    @Singleton
    PublicUrlGuard guard(
            @ConfigProperty(name = "javadaba.net.allow-non-public-targets", defaultValue = "false") boolean allowNonPublic) {
        return allowNonPublic ? PublicUrlGuard.permissive() : PublicUrlGuard.strict();
    }
}
