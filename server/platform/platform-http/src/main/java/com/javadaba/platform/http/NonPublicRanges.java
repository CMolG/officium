package com.javadaba.platform.http;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.List;

/**
 * The address ranges a request from our servers must never reach: everything the IANA IPv4 and IPv6
 * special-purpose registries mark as not globally reachable, plus multicast. Kept as data in its
 * own class so {@link PublicUrlGuard} stays small and this table can be audited line by line.
 *
 * <p>Checked against the IANA registries on 2026-10-22. No name rules ({@code localhost},
 * {@code .local}): resolution already lands those on a listed range.
 *
 * <p>Addresses that embed an IPv4 address are judged by the embedded one as well: IPv4-mapped
 * ({@code ::ffff:0:0/96}, which the JDK already hands back as an {@link Inet4Address}), NAT64
 * ({@code 64:ff9b::/96}), 6to4 ({@code 2002::/16}) and the deprecated IPv4-compatible
 * ({@code ::/96}). Teredo ({@code 2001::/32}) is listed whole.
 *
 * <p>Sonus's station-logo proxy keeps the same table in TypeScript
 * ({@code packages/apps/sonus/src/logic/public-address.ts}, JAVA-1818): a change here is made there too.
 */
final class NonPublicRanges {

    private static final List<String> IPV4 = List.of(
            "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16",
            "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24", "192.168.0.0/16",
            "198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24", "224.0.0.0/4", "240.0.0.0/4");

    private static final List<String> IPV6 = List.of(
            "::/128", "::1/128", "100::/64", "2001::/32", "2001:db8::/32", "fc00::/7", "fe80::/10",
            "fec0::/10", "ff00::/8", "64:ff9b:1::/48");

    private final List<Cidr> v4 = IPV4.stream().map(Cidr::parse).toList();
    private final List<Cidr> v6 = IPV6.stream().map(Cidr::parse).toList();

    boolean contains(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            return matches(v4, bytes);
        }
        return matches(v6, bytes) || embeddedV4(bytes).map(embedded -> matches(v4, embedded)).orElse(false);
    }

    private static java.util.Optional<byte[]> embeddedV4(byte[] v6) {
        if (startsWith(v6, 0x20, 0x02)) {
            return java.util.Optional.of(java.util.Arrays.copyOfRange(v6, 2, 6));
        }
        boolean nat64 = startsWith(v6, 0x00, 0x64, 0xff, 0x9b, 0, 0, 0, 0, 0, 0, 0, 0);
        boolean compatible = startsWith(v6, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        return nat64 || compatible
                ? java.util.Optional.of(java.util.Arrays.copyOfRange(v6, 12, 16))
                : java.util.Optional.empty();
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(List<Cidr> ranges, byte[] address) {
        return ranges.stream().anyMatch(range -> range.contains(address));
    }

    private record Cidr(byte[] base, int prefixBits) {

        static Cidr parse(String text) {
            int slash = text.indexOf('/');
            byte[] base = InetAddress.ofLiteral(text.substring(0, slash)).getAddress();
            return new Cidr(base, Integer.parseInt(text.substring(slash + 1)));
        }

        boolean contains(byte[] address) {
            if (address.length != base.length) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (address[i] != base[i]) {
                    return false;
                }
            }
            int rest = prefixBits % 8;
            if (rest == 0) {
                return true;
            }
            int mask = 0xFF << (8 - rest);
            return (address[fullBytes] & mask) == (base[fullBytes] & mask);
        }
    }
}
