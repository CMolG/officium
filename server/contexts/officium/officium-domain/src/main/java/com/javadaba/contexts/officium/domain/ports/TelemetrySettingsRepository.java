package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.TelemetrySettings;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** A project's trace export settings (card://JAVA-2160). No row means export is off. */
public interface TelemetrySettingsRepository {

    Optional<TelemetrySettings> find(UUID projectId);

    /** Inserts or replaces the project's row. */
    void save(TelemetrySettings settings);

    void delete(UUID projectId);

    /** Every project that exports, for the sweeper. */
    List<TelemetrySettings> listAll();
}
