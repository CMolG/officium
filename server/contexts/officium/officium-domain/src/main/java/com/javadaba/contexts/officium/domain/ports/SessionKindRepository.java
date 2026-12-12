package com.javadaba.contexts.officium.domain.ports;

/** card://JAVA-1845: marks what a session reported as loop or interactive, on its entries and its overhead. */
public interface SessionKindRepository {

    void mark(String sessionRef, String kind);
}
