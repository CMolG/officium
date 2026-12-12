package com.javadaba.apps.api.officium;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;

/**
 * JAVA-411: the entity stream of an Officium JSON write. On the first read it looks past leading
 * whitespace: nothing there, or a bare JSON {@code null}, reads as {@code {}}; anything else is served
 * untouched (only the bytes already looked at are replayed, a real body is never buffered).
 */
final class OfficiumJsonBody extends InputStream {

    private static final byte[] EMPTY_OBJECT = {'{', '}'};
    private static final int NULL_LOOKAHEAD = 4096;

    private final InputStream source;
    private InputStream resolved;

    OfficiumJsonBody(InputStream source) {
        this.source = source;
    }

    @Override
    public int read() throws IOException {
        return resolve().read();
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        return resolve().read(buffer, offset, length);
    }

    @Override
    public void close() throws IOException {
        source.close();
    }

    private InputStream resolve() throws IOException {
        if (resolved == null) {
            resolved = peek();
        }
        return resolved;
    }

    private InputStream peek() throws IOException {
        byte[] seen = new byte[NULL_LOOKAHEAD];
        int count = 0;
        int next = source.read();
        while (next != -1 && count < seen.length) {
            seen[count++] = (byte) next;
            if (!"null".startsWith(text(seen, count))) {
                return replay(seen, count);
            }
            next = source.read();
        }
        if (next != -1) {
            return replay(seen, count, next);
        }
        boolean blank = text(seen, count).isEmpty() || text(seen, count).equals("null");
        return blank ? new ByteArrayInputStream(EMPTY_OBJECT) : new ByteArrayInputStream(seen, 0, count);
    }

    private static String text(byte[] seen, int count) {
        return new String(seen, 0, count, StandardCharsets.UTF_8).trim();
    }

    private InputStream replay(byte[] seen, int count) {
        return new SequenceInputStream(new ByteArrayInputStream(seen, 0, count), source);
    }

    private InputStream replay(byte[] seen, int count, int extra) {
        return new SequenceInputStream(new ByteArrayInputStream(seen, 0, count),
                new SequenceInputStream(new ByteArrayInputStream(new byte[]{(byte) extra}), source));
    }
}
