package com.javadaba.contexts.officium.domain.ports;

import com.javadaba.contexts.officium.domain.Term;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** A project's term store (card://JAVA-1830), keyed by the lower-case canonical name. */
public interface TermRepository {

    /** Every term of the project, by canonical name. */
    List<Term> list(UUID projectId);

    Optional<Term> find(UUID projectId, String canonicalKey);

    /** @return {@code false} when a term with that key already exists. */
    boolean insert(Term term);

    /** @return {@code false} when the stored version is not {@code expectedVersion}. */
    boolean updateIfVersion(Term term, int expectedVersion);

    /** @return {@code false} when there was no such term. */
    boolean delete(UUID projectId, String canonicalKey);
}
