package com.javadaba.contexts.officium.domain;

import java.util.List;

public final class CapabilityInvalid extends OfficiumException {
    public record Error(String path, String message) {
    }
    private final List<Error> errors;

    public CapabilityInvalid(List<Error> errors) {
        super("capability_invalid", "Correct each capability manifest field listed in errors", 400);
        this.errors = List.copyOf(errors);
    }

    public List<Error> errors() {
        return errors;
    }
}
