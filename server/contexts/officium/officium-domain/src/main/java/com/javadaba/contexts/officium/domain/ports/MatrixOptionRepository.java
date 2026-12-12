package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.MatrixOption;
import com.javadaba.contexts.officium.domain.MatrixOptionKind;
import com.javadaba.contexts.officium.domain.Phase;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The options a project imported into its matrix, one per kind, key and phase (card://JAVA-1925). */
public interface MatrixOptionRepository {

    /** Every option of the project, oldest import first. */
    List<MatrixOption> list(UUID projectId);

    Optional<MatrixOption> find(UUID projectId, MatrixOptionKind kind, String key, Phase phase);

    /** Inserts the option, or replaces the one of the same kind, key and phase. */
    void save(UUID projectId, MatrixOption option);
}
