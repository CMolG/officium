package com.javadaba.contexts.officium.domain;

import java.util.Arrays;

/** The vector math of semantic search (JAVA-1669): truncate to the stored dimensions, then compare. */
public final class DocVectors {

    /** The dimensions stored per chunk: {@code text-embedding-3-small} truncated, L2-renormalized. */
    public static final int DIMENSIONS = 512;

    private DocVectors() {
    }

    /** The first {@code dimensions} values, scaled to unit length; a zero vector stays zero. */
    public static float[] truncate(float[] vector, int dimensions) {
        float[] cut = Arrays.copyOf(vector, dimensions);
        double sum = 0;
        for (float value : cut) {
            sum += (double) value * value;
        }
        if (sum == 0) {
            return cut;
        }
        float norm = (float) Math.sqrt(sum);
        for (int i = 0; i < cut.length; i++) {
            cut[i] /= norm;
        }
        return cut;
    }

    /** Cosine of two unit vectors, so their dot product; vectors of different lengths score zero. */
    public static float cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            return 0f;
        }
        float dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot;
    }
}
