package com.javadaba.contexts.officium.domain;

/**
 * A write refused because the project owner's storage is full. It carries the figures and whether the owner
 * already has a plan, so the refusal can say what would make room ([[JAVA-1008]]). The mapper adds them as
 * {@code storage: {usedBytes, limitBytes, neededBytes, hasPlan}}.
 */
public class StorageQuotaExceeded extends OfficiumException {

    private final long usedBytes;
    private final long limitBytes;
    private final long neededBytes;
    private final boolean hasPlan;

    public StorageQuotaExceeded(String message, long usedBytes, long limitBytes, long neededBytes, boolean hasPlan) {
        super("storage_quota_exceeded", message, 403);
        this.usedBytes = usedBytes;
        this.limitBytes = limitBytes;
        this.neededBytes = neededBytes;
        this.hasPlan = hasPlan;
    }

    public long usedBytes() {
        return usedBytes;
    }

    public long limitBytes() {
        return limitBytes;
    }

    public long neededBytes() {
        return neededBytes;
    }

    public boolean hasPlan() {
        return hasPlan;
    }
}
