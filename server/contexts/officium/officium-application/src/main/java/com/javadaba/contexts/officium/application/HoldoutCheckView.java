package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.HoldoutCheck;

import java.util.UUID;

/** One holdout check on the wire (card://JAVA-2156): its label, whether it is a scenario or a command, and its text. */
public record HoldoutCheckView(UUID id, String label, String kind, String text, int position) {

    static HoldoutCheckView of(HoldoutCheck check) {
        return new HoldoutCheckView(check.id(), check.label(), check.kind().wire(), check.text(), check.position());
    }
}
