package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

/** The one rule of which pages a member reads, shared by the search and the graph (JAVA-2245). */
final class DocVisibility {

    /** A published page, or the caller's own draft; binds one parameter, the caller's account id. */
    static final String READABLE = "(p.published_at is not null or p.created_by->>'accountId' = ?)";

    /** Not in the trash and not a template: never a result; binds nothing. */
    static final String LISTED = "p.deleted_at is null and not p.template";

    private DocVisibility() {
    }
}
