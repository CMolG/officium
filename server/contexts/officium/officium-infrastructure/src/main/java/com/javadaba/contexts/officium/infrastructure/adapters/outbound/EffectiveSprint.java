package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

/**
 * The sprint a card is in, as SQL (JAVA-2185): its own, else its epic's. Planning an epic only reads through
 * to its cards, never rewrites them, so a card a person planned elsewhere keeps that sprint.
 */
final class EffectiveSprint {

    private EffectiveSprint() {
    }

    /** The expression for the card aliased {@code alias}: null when neither it nor its live epic is in a sprint. */
    static String of(String alias) {
        return "coalesce(" + alias + ".sprint_id, (select e.sprint_id from officium_card e where e.project_id = "
                + alias + ".project_id and e.key = " + alias + ".epic and e.deleted_at is null))";
    }
}
