package com.javadaba.contexts.officium.domain;

import java.util.UUID;

/** A size-capped blob of a snapshot (the graph, coverage, test facts); one per kind. */
public record SystemaArtifact(UUID id, UUID snapshotId, String kind, int bytes, String content) {
}
