package com.javadaba.contexts.officium.domain;

/** Whether an imported item may be an option for one phase, and the sentence the dialog shows for it. */
public record PhaseFit(Phase phase, boolean fits, String why) {
}
