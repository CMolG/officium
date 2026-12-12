package com.javadaba.contexts.officium.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DocVectorsTest {

    @Test
    void truncatingKeepsTheFirstDimensionsAndRenormalizesToUnitLength() {
        float[] cut = DocVectors.truncate(new float[]{3, 4, 99, 99}, 2);

        assertThat(cut).hasSize(2);
        assertThat(cut[0]).isCloseTo(0.6f, within(1e-6f));
        assertThat(cut[1]).isCloseTo(0.8f, within(1e-6f));
    }

    @Test
    void cosineOfUnitVectorsIsTheirDotProduct() {
        float[] a = DocVectors.truncate(new float[]{1, 0}, 2);
        float[] b = DocVectors.truncate(new float[]{1, 1}, 2);

        assertThat(DocVectors.cosine(a, a)).isCloseTo(1f, within(1e-6f));
        assertThat(DocVectors.cosine(a, b)).isCloseTo(0.7071f, within(1e-4f));
    }

    @Test
    void aZeroVectorStaysZeroAndMismatchedLengthsScoreZero() {
        assertThat(DocVectors.truncate(new float[]{0, 0}, 2)).containsExactly(0f, 0f);
        assertThat(DocVectors.cosine(new float[]{1}, new float[]{1, 0})).isZero();
    }
}
