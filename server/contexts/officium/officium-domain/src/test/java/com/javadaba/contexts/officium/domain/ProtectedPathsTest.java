package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** card://JAVA-2159: the glob dialect (the table the hook benches share) and what a list judges. */
class ProtectedPathsTest {

    @ParameterizedTest
    @CsvFileSource(resources = "/protected-path-glob-table.csv", ignoreLeadingAndTrailingWhitespace = true)
    void theDialectCoversTheWholePathOnly(String glob, String regex, String path, boolean covered) {
        assertThat(ProtectedPathGlob.regex(glob)).isEqualTo(regex);
        assertThat(ProtectedPathGlob.matches(regex, path)).isEqualTo(covered);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "{a,b}", "!secret", "/abs/path", "a\\b"})
    void anEntryOutsideTheDialectIsRefusedWith422(String glob) {
        assertThatThrownBy(() -> ProtectedPathGlob.regex(glob)).isInstanceOfSatisfying(OfficiumException.class,
                e -> assertThat(e.getMessage()).contains("Protected path"));
    }

    @Test
    void anEntryNeedsAReason() {
        assertThatThrownBy(() -> ProtectedPaths.of(true, List.of(new ProtectedPaths.Input("a/**", " "))))
                .isInstanceOf(OfficiumException.class).hasMessageContaining("needs a reason");
    }

    @Test
    void aListOffJudgesNothing() {
        ProtectedPaths off = ProtectedPaths.of(false, List.of(new ProtectedPaths.Input("a/**", "why")));

        assertThat(off.judge(List.of("a/x"), Set.of()).held()).isFalse();
    }

    @Test
    void aPathNamesTheFirstEntryThatCoversItWithItsReason() {
        ProtectedPaths list = ProtectedPaths.of(true, List.of(new ProtectedPaths.Input("ops/**", "Production"),
                new ProtectedPaths.Input("**/*.sh", "Scripts run as root")));

        ProtectedPaths.Judgment judgment = list.judge(List.of("ops/prod/a.sh", "web/readme.md"), Set.of());

        assertThat(judgment.hits()).containsExactly(new ProtectedPaths.Hit("ops/prod/a.sh", "ops/**", "Production"));
        assertThat(judgment.more()).isZero();
    }

    @Test
    void aPathAPersonAllowedIsNotAHitAgain() {
        ProtectedPaths list = ProtectedPaths.of(true, List.of(new ProtectedPaths.Input("ops/**", "Production")));

        assertThat(list.judge(List.of("ops/a", "ops/b"), Set.of("ops/a")).hits()).extracting(
                ProtectedPaths.Hit::path).containsExactly("ops/b");
    }

    @Test
    void hitsAreCappedAndTheRestCounted() {
        ProtectedPaths list = ProtectedPaths.of(true, List.of(new ProtectedPaths.Input("**", "Everything")));
        List<String> many = new ArrayList<>();
        for (int i = 0; i < ProtectedPaths.HITS_MAX + 5; i++) {
            many.add("f" + i);
        }

        ProtectedPaths.Judgment judgment = list.judge(many, Set.of());

        assertThat(judgment.hits()).hasSize(ProtectedPaths.HITS_MAX);
        assertThat(judgment.more()).isEqualTo(5);
    }
}
