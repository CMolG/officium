package com.javadaba.apps.local.standins;

import com.javadaba.contexts.officium.domain.ports.DocSubscriptionInbox;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/** Documentation notices are not delivered anywhere in Officium Local: there is no ecosystem inbox. */
@ApplicationScoped
public class LocalDocSubscriptionInbox implements DocSubscriptionInbox {

    @Override
    public void publish(UUID accountId, Notice notice) {
        // No inbox to deliver to.
    }
}
