package com.javadaba.contexts.officium.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A project's closed list of wake reasons (JAVA-1831): why a card may wake a person. Off until the owner writes a
 * list; a project with no row has an empty list. The reason a card names is not stored, it is read from the card's
 * {@code Wakes a person: <reason>} line.
 */
public final class WakeReasons {

    public static final int MAX_REASONS = 20;
    public static final String LINE_LABEL = "Wakes a person";

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");
    private static final Pattern LINE = Pattern.compile(
            "(?m)^\\s*(?:[-*]\\s+)?\\**" + LINE_LABEL + "\\**:\\**[ \\t]*(\\S.*)$");
    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\d+\\.\\s*");

    private WakeReasons() {
    }

    public record Reason(String id, String name, String hint) {
    }

    /** The list, in the owner's order; empty means the check is off. */
    public record Listing(List<Reason> reasons) {

        public static final Listing OFF = new Listing(List.of());

        public boolean enabled() {
            return !reasons.isEmpty();
        }
    }

    /** The list as a client sends it; {@link #of} checks it. */
    public static Listing of(List<Reason> input) {
        List<Reason> reasons = input == null ? List.of() : input;
        if (reasons.size() > MAX_REASONS) {
            throw new InvalidException("reasons", "A project keeps at most " + MAX_REASONS + " wake reasons.");
        }
        Set<String> ids = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < reasons.size(); i++) {
            Reason reason = reasons.get(i);
            String at = "reasons[" + i + "].";
            if (reason == null || reason.id() == null || !ID.matcher(reason.id()).matches()) {
                throw new InvalidException(at + "id", "id is lowercase letters, digits and hyphens, 1 to 40 long.");
            }
            if (!ids.add(reason.id())) {
                throw new InvalidException(at + "id", "id " + reason.id() + " is used twice.");
            }
            if (reason.name() == null || reason.name().isBlank() || reason.name().strip().length() > 60) {
                throw new InvalidException(at + "name", "name is 1 to 60 characters.");
            }
            if (!names.add(reason.name().strip().toLowerCase(Locale.ROOT))) {
                throw new InvalidException(at + "name", "name " + reason.name().strip() + " is used twice.");
            }
            if (reason.hint() != null && reason.hint().length() > 300) {
                throw new InvalidException(at + "hint", "hint is at most 300 characters.");
            }
        }
        return new Listing(reasons.stream()
                .map(r -> new Reason(r.id(), r.name().strip(), r.hint() == null ? "" : r.hint().strip())).toList());
    }

    /** The listed reason a description's {@code Wakes a person:} line names, matched by id or name. */
    public static Optional<Reason> named(Listing list, String description) {
        if (list == null || description == null) {
            return Optional.empty();
        }
        Matcher line = LINE.matcher(description);
        if (!line.find()) {
            return Optional.empty();
        }
        String value = LEADING_NUMBER.matcher(line.group(1).strip().replace("*", "")).replaceFirst("").strip();
        if (value.endsWith(".")) {
            value = value.substring(0, value.length() - 1).strip();
        }
        return find(list, value);
    }

    /** The listed reason whose id or name is {@code value}, ignoring case. */
    public static Optional<Reason> find(Listing list, String value) {
        if (list == null || value == null) {
            return Optional.empty();
        }
        String wanted = value.strip();
        return list.reasons().stream()
                .filter(r -> r.id().equalsIgnoreCase(wanted) || r.name().equalsIgnoreCase(wanted)).findFirst();
    }

    /** {@code 422 wake_reasons_invalid}; {@code field} names the entry that broke. */
    public static final class InvalidException extends OfficiumException {

        private final String field;

        InvalidException(String field, String message) {
            super("wake_reasons_invalid", message, 422);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** {@code 409 contract_unmet}: an agent's human card names no wake reason; {@link #reasons()} is the list. */
    public static final class RequiredException extends OfficiumException {

        private final transient List<Reason> reasons;

        RequiredException(String message, List<Reason> reasons) {
            super(CategoryContracts.CONTRACT_UNMET, message, 409);
            this.reasons = reasons;
        }

        public List<Reason> reasons() {
            return reasons;
        }
    }
}
