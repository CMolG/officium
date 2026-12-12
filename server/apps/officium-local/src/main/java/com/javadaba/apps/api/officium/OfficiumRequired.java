package com.javadaba.apps.api.officium;

import com.javadaba.contexts.officium.domain.Executor;
import com.javadaba.contexts.officium.domain.LinkType;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.RunState;
import com.javadaba.contexts.officium.domain.Status;

import java.util.Locale;

/**
 * JAVA-411: a JSON write with no body is read as {@code {}}, so a field the endpoint cannot do
 * without arrives null. It is answered with a 400 that names the field to send, never a 500.
 */
final class OfficiumRequired {

    private OfficiumRequired() {
    }

    static Status status(String value) {
        return Status.fromWire(field(value, "status"));
    }

    static RunState runState(String value) {
        return RunState.fromWire(field(value, "runState"));
    }

    static Executor executor(String value) {
        return Executor.fromWire(field(value, "executor"));
    }

    static LinkType linkType(String type) {
        return LinkType.valueOf(field(type, "type").toUpperCase(Locale.ROOT));
    }

    static <T> T field(T value, String name) {
        if (value == null) {
            throw OfficiumException.badRequest(name + "_required", "Send \"" + name + "\" in the request body");
        }
        return value;
    }
}
