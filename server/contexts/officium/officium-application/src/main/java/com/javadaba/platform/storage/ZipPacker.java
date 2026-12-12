package com.javadaba.platform.storage;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes files into a zip as a stream, one buffer at a time, so an album never sits in memory. Photos
 * and videos are already compressed, so entries are stored with the fastest deflate level. Two files
 * with the same name keep both: the second becomes {@code name (2).ext}.
 */
public final class ZipPacker implements AutoCloseable {

    private final Counting counting;
    private final ZipOutputStream zip;
    private final Set<String> names = new HashSet<>();
    private final byte[] buffer = new byte[64 * 1024];

    public ZipPacker(OutputStream out) {
        this.counting = new Counting(out);
        this.zip = new ZipOutputStream(counting);
        this.zip.setLevel(Deflater.BEST_SPEED);
    }

    /** Bytes handed to the underlying stream so far (the zip buffers a little). */
    public long written() {
        return counting.count;
    }

    /** Adds a file; when its name is taken the serial tells the two apart, then a counter if even that is taken. */
    public void add(String fileName, int serial, InputStream content) throws IOException {
        zip.setLevel(Deflater.BEST_SPEED);
        zip.putNextEntry(new ZipEntry(unique(clean(fileName), serial)));
        int read;
        while ((read = content.read(buffer)) >= 0) {
            zip.write(buffer, 0, read);
        }
        zip.closeEntry();
    }

    /**
     * Adds an entry at exactly {@code entryPath} (slashes make folders, nothing is renamed). {@code compress}
     * deflates at the default level; false uses the fastest, for bytes that are already compressed.
     */
    public void put(String entryPath, InputStream content, boolean compress) throws IOException {
        zip.setLevel(compress ? Deflater.DEFAULT_COMPRESSION : Deflater.BEST_SPEED);
        names.add(entryPath);
        zip.putNextEntry(new ZipEntry(entryPath));
        int read;
        while ((read = content.read(buffer)) >= 0) {
            zip.write(buffer, 0, read);
        }
        zip.closeEntry();
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }

    private static String clean(String fileName) {
        String name = fileName.replaceAll("[\\p{Cntrl}/\\\\]+", " ").strip();
        return name.isEmpty() ? "file" : name;
    }

    private String unique(String name, int serial) {
        if (names.add(name)) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        if (serial > 0 && names.add(stem + " " + String.format("%04d", serial) + ext)) {
            return stem + " " + String.format("%04d", serial) + ext;
        }
        for (int n = 2;; n++) {
            String candidate = stem + " (" + n + ")" + ext;
            if (names.add(candidate)) {
                return candidate;
            }
        }
    }

    private static final class Counting extends FilterOutputStream {

        private long count;

        Counting(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            count++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            count += len;
        }
    }
}
