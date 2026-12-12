package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.Phase;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * card://JAVA-2851: the review units a loop must not hand out while the environment they need is down. A review whose
 * checks cannot run ends with no verdict and wastes the session, so the pick leaves it out. {@code down} is the
 * supervisor's preflight answer: suite names, and {@code dev-api} when nothing listens on the dev API.
 *
 * <p>A unit needs a down suite when its card's action plan names it as a code span ({@code `api-e2e`}) or after
 * {@code --only} ({@code --only api-e2e,sonus}); with {@code dev-api} down, a {@code touches-ui} card's review needs it
 * for the rendered app. Only review units are ever left out. A name that matches no suite matches nothing.
 */
public final class EnvironmentNeeds {

    public static final String DEV_API = "dev-api";
    private static final Pattern CODE_SPAN = Pattern.compile("`([^`\\n]+)`");
    private static final Pattern ONLY = Pattern.compile("--only[=\\s]+([A-Za-z0-9_.,-]+)");

    private EnvironmentNeeds() {
    }

    /** The units to leave out for {@code down}; nothing is left out when it is empty. */
    public static Predicate<WorkPick> leavingOut(Set<String> down) {
        if (down.isEmpty()) {
            return unit -> false;
        }
        return unit -> PhasedPick.phaseOf(unit) == Phase.REVIEW && needsDown(unit.card(), down);
    }

    private static boolean needsDown(CardView card, Set<String> down) {
        if (down.contains(DEV_API) && card.signals() != null && card.signals().contains("touches-ui")) {
            return true;
        }
        String plan = card.actionPlan();
        if (plan == null || plan.isBlank()) {
            return false;
        }
        Matcher spans = CODE_SPAN.matcher(plan);
        while (spans.find()) {
            if (down.contains(spans.group(1).strip())) {
                return true;
            }
        }
        Matcher only = ONLY.matcher(plan);
        while (only.find()) {
            for (String name : List.of(only.group(1).split(","))) {
                if (down.contains(name.strip())) {
                    return true;
                }
            }
        }
        return false;
    }
}
