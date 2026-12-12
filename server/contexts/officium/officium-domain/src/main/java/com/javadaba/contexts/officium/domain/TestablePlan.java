package com.javadaba.contexts.officium.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What a checkpoint's plan states before it leaves Refine (card://JAVA-2612, spec Part II Wave 2), so the session that
 * builds it, and the one that reviews it, read the same testable promise instead of prose: the signatures it adds or
 * changes ({@code Contract:}), its boolean conditions ({@code Conditions:}), its error modes ({@code Error modes:}),
 * the tests that prove it ({@code Test specs:}), and Yes/No acceptance criteria ({@code Acceptance:} followed by at
 * least one question). Each section is a line that opens with its label; its body may follow on the same line or the
 * next ones.
 */
public final class TestablePlan {

    /** The labels, in the order a plan states them. */
    public static final List<String> SECTIONS = List.of("Contract:", "Conditions:", "Error modes:", "Test specs:",
            "Acceptance:");

    private static final Pattern STEP = Pattern.compile("^\\d+[.)]\\s+(.*)$");

    private TestablePlan() {
    }

    /** What the plan is missing, one sentence each; empty when it states all of it. */
    public static List<String> problems(String plan) {
        List<String> lines = plan.lines().map(String::strip).toList();
        List<String> problems = new ArrayList<>();
        List<String> absent = SECTIONS.stream()
                .filter(label -> lines.stream().noneMatch(line -> line.startsWith(label))).toList();
        if (!absent.isEmpty()) {
            problems.add("the action plan states no " + String.join(", ", absent)
                    + " (a checkpoint of an epic plans its signatures, conditions, error modes, test specs and Yes/No"
                    + " acceptance)");
        }
        int acceptance = indexOf(lines, "Acceptance:");
        if (acceptance >= 0 && lines.subList(acceptance, lines.size()).stream().noneMatch(line -> line.endsWith("?"))) {
            problems.add("the action plan's Acceptance: asks no Yes/No question (each criterion ends with `?`)");
        }
        return problems;
    }

    /**
     * The numbered steps that name no check (card://JAVA-2847): each names it with {@code check:} on its own line
     * (any case, anywhere in it) or on a following {@code Check:} line, before the next step. A plan with no numbered
     * step is named too.
     */
    public static List<String> stepProblems(String plan) {
        List<String> lines = plan.lines().map(String::strip).toList();
        List<String> problems = new ArrayList<>();
        int steps = 0;
        for (int i = 0; i < lines.size(); i++) {
            var step = STEP.matcher(lines.get(i));
            if (!step.matches()) {
                continue;
            }
            steps++;
            boolean checked = step.group(1).toLowerCase(java.util.Locale.ROOT).contains("check:");
            for (int j = i + 1; !checked && j < lines.size() && !STEP.matcher(lines.get(j)).matches(); j++) {
                checked = lines.get(j).toLowerCase(java.util.Locale.ROOT).startsWith("check:");
            }
            if (!checked) {
                String title = step.group(1);
                problems.add("step " + steps + " (" + (title.length() > 40 ? title.substring(0, 40) + "..." : title)
                        + ") names no check (add `check: <command or test>` to the line, or a `Check:` line under it)");
            }
        }
        if (steps == 0) {
            problems.add("the action plan has no numbered steps, each naming its check");
        }
        return problems;
    }

    /** What a touches-ui plan lacks (card://JAVA-2847): the states and the viewports it will be checked at. */
    public static List<String> uiProblems(String plan) {
        List<String> lines = plan.lines().map(String::strip).toList();
        return List.of("States:", "Viewports:").stream()
                .filter(label -> lines.stream().noneMatch(line -> line.startsWith(label)))
                .map(label -> "the action plan of a touches-ui card has no `" + label + "` line").toList();
    }

    private static int indexOf(List<String> lines, String label) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(label)) {
                return i;
            }
        }
        return -1;
    }
}
