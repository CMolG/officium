package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.MatrixOption;
import com.javadaba.contexts.officium.domain.PhaseFit;

import java.time.Instant;
import java.util.UUID;

/** What the REST and MCP surfaces answer: kind and phase as their wire words, like every other Officium payload. */
public final class MatrixOptionViews {

    private MatrixOptionViews() {
    }

    public record OptionView(String kind, String key, int version, String phase, UUID importedBy, Instant importedAt) {

        public static OptionView of(MatrixOption o) {
            return new OptionView(o.kind().wire(), o.key(), o.version(), o.phase().wire(), o.importedBy(),
                    o.importedAt());
        }
    }

    public record FitView(String phase, boolean fits, String why) {

        public static FitView of(PhaseFit f) {
            return new FitView(f.phase().wire(), f.fits(), f.why());
        }
    }

    public record ImportView(String status, OptionView option) {

        public static ImportView of(MatrixOptionService.Result r) {
            return new ImportView(r.status(), OptionView.of(r.option()));
        }
    }
}
