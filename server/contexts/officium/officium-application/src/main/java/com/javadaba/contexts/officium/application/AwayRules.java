package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.application.AwayService.Summary;
import com.javadaba.contexts.officium.domain.ActorKind;
import com.javadaba.contexts.officium.domain.Away;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.Status;
import com.javadaba.contexts.officium.domain.ports.HomeFacts;
import java.time.Instant;

/** The arithmetic of the return note (card://JAVA-2394), pure: creation-aware deliveries and genuine arrivals during the period. */
final class AwayRules {

    private AwayRules() {
    }

    /** What the board recorded from the start of the away period to its end, and what waits on the person. */
    static Summary summary(Away period, HomeFacts.AwayFacts facts) {
        var moves = DeliveryFlow.awayMoves(facts.cards(), facts.history());
        var arrivals = DeliveryFlow.lastArrivals(moves);
        int inReview = (int) facts.cards().stream().filter(c -> c.status() == Status.REVIEW)
                .filter(c -> during(period, arrivals.get(c.id()))).count();
        var deliveries = DeliveryFlow.deliveries(moves).stream()
                .filter(d -> during(period, d.deliveredAt())).toList();
        int agents = (int) deliveries.stream().filter(d -> d.by() != null && d.by().kind() == ActorKind.AGENT).count();
        return new Summary(period.since(), period.windowEnd(), deliveries.size(), agents, facts.waiting().size(),
                inReview);
    }

    static boolean during(Away period, Instant at) {
        return at != null && !at.isBefore(period.since()) && at.isBefore(period.windowEnd());
    }
}
