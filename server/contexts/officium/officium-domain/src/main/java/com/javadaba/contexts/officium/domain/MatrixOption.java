package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A market item a project imported as an option for one phase of its matrix (card://JAVA-1925, ADR 0018): a reference
 * and a version, never a copy of the item's text.
 */
public record MatrixOption(MatrixOptionKind kind, String key, int version, Phase phase, UUID importedBy,
        Instant importedAt) {
}
