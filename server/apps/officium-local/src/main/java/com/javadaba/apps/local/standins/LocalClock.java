package com.javadaba.apps.local.standins;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import java.time.Clock;

/** The wall clock Officium Local injects where Cloud gets one from a module the edition leaves out. */
@ApplicationScoped
class LocalClock {

    @Produces
    @DefaultBean
    Clock clock() {
        return Clock.systemUTC();
    }
}
