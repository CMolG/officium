package com.javadaba.contexts.officium.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * card://JAVA-1854: what one session started with, as its harness read it from the transcript: the first model
 * call's input and cache split, the client version that wrote it and the tool surface per MCP server
 * ({@code tools} is null when the client wrote no request shape).
 */
public record SessionStart(UUID projectId, String sessionRef, String machine, String kind, String clientVersion,
        String model, long inputTokens, long cacheReadTokens, long cacheWrite5mTokens, long cacheWrite1hTokens,
        List<ToolSurface> tools, Instant startedAt) {

    public SessionStart {
        if (inputTokens < 0 || cacheReadTokens < 0 || cacheWrite5mTokens < 0 || cacheWrite1hTokens < 0) {
            throw new IllegalArgumentException("Token counts cannot be negative");
        }
    }

    /** The whole start context: what the first call read, wrote or paid fresh. */
    public long totalTokens() {
        return inputTokens + cacheReadTokens + cacheWrite5mTokens + cacheWrite1hTokens;
    }

    /** One MCP server's share of the tool surface ({@code builtin} for the client's own tools). */
    public record ToolSurface(String server, int tools, long chars, int deferred) {
    }
}
