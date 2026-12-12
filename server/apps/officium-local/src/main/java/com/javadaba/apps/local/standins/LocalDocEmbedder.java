package com.javadaba.apps.local.standins;

import com.javadaba.contexts.officium.domain.ports.DocEmbedder;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/** Officium Local has no embedding provider: search stays lexical and the indexer has nothing to embed. */
@ApplicationScoped
public class LocalDocEmbedder implements DocEmbedder {

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public Embedded embed(List<String> texts) {
        throw new Unavailable("Officium Local has no embedding provider", null);
    }
}
