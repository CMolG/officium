package com.javadaba.contexts.officium.domain;

/**
 * How many collaborators an owner has across all their projects, against the cap they include
 * (JAVA-1009). The owner is not counted. A null cap is no cap: Business pays per seat (JAVA-1010).
 */
public record CollaboratorQuota(int used, Integer cap) {
}
