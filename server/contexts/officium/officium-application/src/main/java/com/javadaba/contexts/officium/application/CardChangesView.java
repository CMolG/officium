package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What a board holding a copy needs to catch up (card://JAVA-45); the heavy text fields stay out of the feed. */
public record CardChangesView(Instant asOf,
        @JsonIgnoreProperties( {
                "description", "actionPlan"}) List<CardView> cards,
        List<UUID> removed){
}
