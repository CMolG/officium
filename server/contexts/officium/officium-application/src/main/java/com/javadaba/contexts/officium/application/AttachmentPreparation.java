package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.AttachmentContentTypes;
import com.javadaba.contexts.officium.domain.DocAttachment;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.platform.image.ImageLimits;
import com.javadaba.platform.image.ImageReducer;
import com.javadaba.platform.image.ImageRefusedException;
import com.javadaba.platform.image.ImageSniff;
import com.javadaba.platform.image.KeepAsSent;
import com.javadaba.platform.image.ReadableImageReducer;
import com.javadaba.platform.image.ReducedImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * What a file becomes before Officium keeps it, for a documentation page (JAVA-798, ADR 0023) and for a card
 * (JAVA-3090). The content is sniffed, never trusted to its declared type. A JPEG or PNG is reduced on the server,
 * one at a time across the whole API: {@link Reduction#NO_VISIBLE_LOSS} for a page, which a person reads, and
 * {@link Reduction#AI_READABLE} for a card, the lightest file an AI can still read. GIF and WebP are kept as sent,
 * without their metadata. Every other file must be an allowed type.
 */
@ApplicationScoped
public class AttachmentPreparation {

    /** How hard an image is reduced. */
    public enum Reduction {
        NO_VISIBLE_LOSS, AI_READABLE
    }

    /** The bytes to keep, what they are, and an image's stored size (0 x 0 when unknown or not an image). */
    public record Prepared(DocAttachment.Kind kind, String contentType, byte[] data, int width, int height) {
    }

    private final long maxPixels;
    private final Semaphore reducing;
    private final long busyWaitSeconds;

    @Inject
    public AttachmentPreparation(
            @ConfigProperty(name = "officium.docs.images.max-pixels", defaultValue = "25000000") long maxPixels,
            @ConfigProperty(name = "officium.docs.images.concurrency", defaultValue = "1") int concurrency,
            @ConfigProperty(name = "officium.docs.images.busy-wait-seconds", defaultValue = "30") long busyWait) {
        this.maxPixels = maxPixels;
        this.reducing = new Semaphore(Math.max(1, concurrency));
        this.busyWaitSeconds = busyWait;
    }

    public Prepared prepare(byte[] bytes, String declaredType, Reduction reduction) {
        ImageSniff.Kind sniffed = ImageSniff.sniff(bytes);
        ImageLimits limits = new ImageLimits(Math.max(bytes.length, 1), maxPixels);
        try {
            switch (sniffed) {
                case JPEG, PNG :
                    ReducedImage reduced = reduce(bytes, limits, reduction);
                    if (reduced.bytes().length > bytes.length) {
                        return new Prepared(DocAttachment.Kind.IMAGE, typeOf(sniffed), bytes, reduced.width(),
                                reduced.height());
                    }
                    String type = reduced.format() == com.javadaba.platform.image.ImageFormat.JPEG
                            ? "image/jpeg"
                            : "image/png";
                    return new Prepared(DocAttachment.Kind.IMAGE, type, reduced.bytes(), reduced.width(),
                            reduced.height());
                case GIF, WEBP :
                    return new Prepared(DocAttachment.Kind.IMAGE, typeOf(sniffed),
                            KeepAsSent.strip(bytes, sniffed, limits), 0, 0);
                case APNG, AVIF, HEIF, TIFF :
                    throw new OfficiumException("unsupported_image", unsupportedImageWords(sniffed), 415);
                default :
                    return file(bytes, declaredType);
            }
        } catch (ImageRefusedException ex) {
            throw refusal(ex);
        }
    }

    public static String sha256(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private ReducedImage reduce(byte[] bytes, ImageLimits limits, Reduction reduction) {
        try {
            if (!reducing.tryAcquire(busyWaitSeconds, TimeUnit.SECONDS)) {
                throw new OfficiumException("image_busy", "Other images are being optimized right now: try again in "
                        + "a moment", 503);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new OfficiumException("image_busy", "The upload was interrupted: try again", 503);
        }
        try {
            return reduction == Reduction.AI_READABLE
                    ? new ReadableImageReducer(limits).reduce(bytes)
                    : new ImageReducer(limits).reduce(bytes);
        } finally {
            reducing.release();
        }
    }

    private static String typeOf(ImageSniff.Kind kind) {
        return switch (kind) {
            case JPEG -> "image/jpeg";
            case GIF -> "image/gif";
            case WEBP -> "image/webp";
            default -> "image/png";
        };
    }

    private static Prepared file(byte[] bytes, String declaredType) {
        String type = declaredType == null || declaredType.isBlank()
                ? "application/octet-stream"
                : declaredType.split(";")[0].strip().toLowerCase(Locale.ROOT);
        if (type.startsWith("image/") && !type.equals("image/svg+xml")) {
            throw OfficiumException.badRequest("image_malformed", "The file is not a readable image: export it again "
                    + "as a PNG or JPEG");
        }
        if (!AttachmentContentTypes.ALLOWED.contains(type)) {
            throw new OfficiumException("unsupported_attachment_type", "Files of type " + type + " are not accepted "
                    + "(SVG is code, so it is never kept). Officium takes images (JPEG, PNG, GIF, WebP), PDF, text, "
                    + "CSV, JSON, ZIP and Word or Excel files", 415);
        }
        return new Prepared(DocAttachment.Kind.FILE, type, bytes, 0, 0);
    }

    private static String unsupportedImageWords(ImageSniff.Kind kind) {
        String what = switch (kind) {
            case AVIF -> "AVIF";
            case HEIF -> "HEIC";
            case TIFF -> "TIFF";
            default -> "animated PNG";
        };
        return what + " images cannot be added: export the image as a PNG or JPEG and add that";
    }

    private static OfficiumException refusal(ImageRefusedException ex) {
        return switch (ex.reason()) {
            case TOO_MANY_PIXELS -> OfficiumException.badRequest("image_too_many_pixels",
                    "The image is too large in pixels (" + ex.detail() + "): scale it down and add it again");
            case TOO_MANY_BYTES -> new OfficiumException("attachment_too_large", "The file is too large", 413);
            case UNSUPPORTED_FORMAT -> new OfficiumException("unsupported_image", "This image format cannot be added: "
                    + "export it as a PNG or JPEG", 415);
            case MALFORMED -> OfficiumException.badRequest("image_malformed", "The file is not a readable image: "
                    + "export it again as a PNG or JPEG");
        };
    }
}
