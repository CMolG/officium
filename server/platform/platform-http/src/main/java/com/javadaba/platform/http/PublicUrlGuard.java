package com.javadaba.platform.http;

import com.javadaba.platform.http.BlockedTargetException.Reason;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The one answer to "may our servers connect to this URL?". A request from our network to a URL a
 * tenant or a third-party catalog chose is an SSRF unless every address the host resolves to is a
 * public one; this class is where that is decided, for every adapter that fetches such a URL.
 *
 * <p>It refuses, and never normalizes into something acceptable: anything but {@code http} or
 * {@code https}, a missing host, a URL over {@value #MAX_URL_LENGTH} characters or with control
 * characters or whitespace, a host that does not resolve (fail closed), and a host that resolves to
 * ANY non-public address, so a name answering a public and a private address together is refused.
 *
 * <p>{@link #check} returns the vetted {@link URI}; the caller must connect with that object and
 * not re-parse the original string, which another parser could read differently.
 *
 * <p>No static state: the resolver and the exemption are constructor arguments, so tests answer
 * names deterministically and exempt one loopback port for a fake server.
 */
public final class PublicUrlGuard {

    static final int MAX_URL_LENGTH = 2048;

    /** Resolves a host to every address it answers, like {@link InetAddress#getAllByName}. */
    @FunctionalInterface
    public interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final Resolver resolver;
    private final Predicate<InetAddress> exempt;
    private final boolean checkAddresses;
    private final NonPublicRanges ranges = new NonPublicRanges();

    public PublicUrlGuard(Resolver resolver, Predicate<InetAddress> exempt) {
        this(resolver, exempt, true);
    }

    private PublicUrlGuard(Resolver resolver, Predicate<InetAddress> exempt, boolean checkAddresses) {
        this.resolver = resolver;
        this.exempt = exempt;
        this.checkAddresses = checkAddresses;
    }

    /** The JDK resolver, nothing exempt. */
    public static PublicUrlGuard strict() {
        return new PublicUrlGuard(InetAddress::getAllByName, address -> false);
    }

    /**
     * The local-fakes switch: the URL shape is still enforced, but there is no address decision to
     * make, so the host is not even resolved (a test can name a host that does not exist).
     */
    public static PublicUrlGuard permissive() {
        return new PublicUrlGuard(InetAddress::getAllByName, address -> true, false);
    }

    public URI check(String url) throws BlockedTargetException {
        if (url == null || url.length() > MAX_URL_LENGTH || hasControlOrSpace(url)) {
            throw new BlockedTargetException(Reason.MALFORMED, null);
        }
        try {
            return check(new URI(url));
        } catch (java.net.URISyntaxException ex) {
            throw new BlockedTargetException(Reason.MALFORMED, null);
        }
    }

    public URI check(URI uri) throws BlockedTargetException {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new BlockedTargetException(Reason.SCHEME, null);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BlockedTargetException(Reason.HOST, null);
        }
        if (!checkAddresses) {
            return uri;
        }
        InetAddress[] addresses = resolve(host);
        for (InetAddress address : addresses) {
            if (!exempt.test(address) && ranges.contains(address)) {
                throw new BlockedTargetException(Reason.NON_PUBLIC, host);
            }
        }
        return uri;
    }

    private InetAddress[] resolve(String host) throws BlockedTargetException {
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException | RuntimeException ex) {
            throw new BlockedTargetException(Reason.UNRESOLVED, host);
        }
        if (addresses == null || addresses.length == 0) {
            throw new BlockedTargetException(Reason.UNRESOLVED, host);
        }
        return addresses;
    }

    private static boolean hasControlOrSpace(String url) {
        return url.chars().anyMatch(c -> c <= 0x20 || c == 0x7F);
    }
}
