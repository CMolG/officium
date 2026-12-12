package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

/**
 * Which cards {@code cards.next} can answer, as SQL (card://JAVA-2674): a card in Review, Ready, To do or Refine, a Deploy
 * card already in main, or a Doing card nobody holds any more. A Deploy card is in main when a commit link is merged and
 * no link of any kind is still open; one with no commit link is never answered. A Doing card is orphaned when no
 * request waits on a person and its open run was last seen more than an hour ago (with no open run, the card itself was
 * last touched then; the lookup rides uq_officium_agent_run_open).
 */
final class NextAnswerable {

    /** How long a Doing card stays silent before the loop takes it back. */
    private static final String ORPHAN_AFTER = "interval '60 minutes'";

    private NextAnswerable() {
    }

    /** The predicate for the card aliased {@code card}; it binds no parameter. */
    static String of(String card) {
        return "(" + card + ".status in " + JdbcCardRepository.NEXT_PHASES + " or " + deployInMain(card) + " or "
                + orphanedDoing(card) + ")";
    }

    private static String deployInMain(String card) {
        return "(" + card + ".status = 'deploy' and exists (select 1 from officium_card_dev_link d "
                + "where d.card_id = " + card + ".id and d.kind = 'commit' and d.state = 'merged') "
                + "and not exists (select 1 from officium_card_dev_link o where o.card_id = " + card
                + ".id and o.state = 'open'))";
    }

    private static String orphanedDoing(String card) {
        return "(" + card + ".status = 'doing' and not exists (select 1 from officium_card_request q "
                + "where q.card_id = " + card + ".id and q.status = 'open') and coalesce((select max(r.last_seen_at) "
                + "from officium_agent_run r where r.card_id = " + card + ".id and r.ended_at is null), " + card
                + ".updated_at) < now() - "
                + ORPHAN_AFTER + ")";
    }
}
