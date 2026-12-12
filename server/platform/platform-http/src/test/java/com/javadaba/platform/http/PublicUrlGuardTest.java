package com.javadaba.platform.http;

import com.javadaba.platform.http.BlockedTargetException.Reason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicUrlGuardTest {

    private static final PublicUrlGuard STRICT = PublicUrlGuard.strict();

    private static void assertRefused(String url, Reason reason) {
        assertThatThrownBy(() -> STRICT.check(url))
                .isInstanceOfSatisfying(BlockedTargetException.class, ex -> assertThat(ex.reason()).isEqualTo(reason));
    }

    private static String v4(String ip) {
        return "http://" + ip + "/path";
    }

    private static String v6(String ip) {
        return "http://[" + ip + "]/path";
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0.0.0.0", "0.255.255.255", "10.0.0.0", "10.255.255.255", "100.64.0.0", "100.127.255.255",
            "127.0.0.0", "127.0.0.1", "127.255.255.255", "169.254.0.0", "169.254.169.254", "169.254.255.255",
            "172.16.0.0", "172.31.255.255", "192.0.0.0", "192.0.0.255", "192.0.2.0", "192.0.2.255",
            "192.88.99.0", "192.88.99.255", "192.168.0.0", "192.168.255.255", "198.18.0.0", "198.19.255.255",
            "198.51.100.0", "198.51.100.255", "203.0.113.0", "203.0.113.255", "224.0.0.0", "239.255.255.255",
            "240.0.0.0", "255.255.255.255"})
    void refusesEveryIpv4RangeAtItsFirstAndLastAddress(String ip) {
        assertRefused(v4(ip), Reason.NON_PUBLIC);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1.0.0.0", "8.8.8.8", "9.255.255.255", "11.0.0.0", "100.63.255.255", "100.128.0.0",
            "126.255.255.255", "128.0.0.0", "169.253.255.255", "169.255.0.0", "172.15.255.255", "172.32.0.0",
            "192.0.1.0", "192.0.3.0", "192.88.98.255", "192.88.100.0", "192.167.255.255", "192.169.0.0",
            "198.17.255.255", "198.20.0.0", "198.51.99.255", "198.51.101.0", "203.0.112.255", "203.0.114.0",
            "223.255.255.255"})
    void admitsTheAddressesJustOutsideEachIpv4Range(String ip) throws Exception {
        assertThat(STRICT.check(v4(ip))).isEqualTo(URI.create(v4(ip)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "::", "::1", "100::", "100::ffff:ffff:ffff:ffff", "2001::", "2001:0:ffff:ffff:ffff:ffff:ffff:ffff",
            "2001:db8::", "2001:db8:ffff::1", "fc00::", "fdff:ffff:ffff:ffff:ffff:ffff:ffff:ffff", "fe80::",
            "febf::1", "fec0::", "feff::1", "ff00::", "ff02::1", "64:ff9b:1::", "64:ff9b:1:ffff::1"})
    void refusesEveryIpv6Range(String ip) {
        assertRefused(v6(ip), Reason.NON_PUBLIC);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2606:4700:4700::1111", "2a00:1450:4001::1", "2000::", "100:0:0:1::", "2001:1::1", "2001:db9::1",
            "fbff::1", "fe7f::1", "64:ff9b:2::1", "101::"})
    void admitsAddressesOutsideEveryIpv6Range(String ip) throws Exception {
        assertThat(STRICT.check(v6(ip)).getHost()).isEqualTo("[" + ip + "]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "::ffff:127.0.0.1", "::ffff:7f00:1", "::ffff:a9fe:a9fe", "::7f00:1", "64:ff9b::7f00:1",
            "64:ff9b::a9fe:a9fe", "2002:7f00:1::", "2002:a9fe:a9fe::", "2002:a00:1::1"})
    void judgesAnEmbeddedIpv4ByTheEmbeddedAddress(String ip) {
        assertRefused(v6(ip), Reason.NON_PUBLIC);
    }

    @ParameterizedTest
    @ValueSource(strings = {"::ffff:8.8.8.8", "64:ff9b::808:808", "2002:808:808::"})
    void admitsAnEmbeddedPublicIpv4(String ip) throws Exception {
        assertThat(STRICT.check(v6(ip))).isNotNull();
    }

    @Test
    void judgesAnIpv4MappedAddressBuiltFromRawBytes() throws Exception {
        byte[] mapped = new byte[16];
        mapped[10] = (byte) 0xFF;
        mapped[11] = (byte) 0xFF;
        mapped[12] = 10;
        mapped[15] = 1;
        PublicUrlGuard guard = new PublicUrlGuard(host -> new InetAddress[]{InetAddress.getByAddress(mapped)},
                a -> false);

        assertThatThrownBy(() -> guard.check("http://example.test/"))
                .isInstanceOfSatisfying(BlockedTargetException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(Reason.NON_PUBLIC));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://2130706433/", "http://0x7f.1/", "http://0x7f000001/", "http://127.1/",
            "http://[::1]/", "http://[::ffff:127.0.0.1]/", "http://[::ffff:7f00:1]/", "http://[fe80::1%25eth0]/",
            "http://localhost./", "http://LOCALHOST/", "http://user@127.0.0.1/", "http://user:pass@[::1]:8080/",
            "HTTP://127.0.0.1/"})
    void refusesEveryLiteralSpellingOfAnInternalAddress(String url) {
        assertThatThrownBy(() -> STRICT.check(url)).isInstanceOf(BlockedTargetException.class);
    }

    /**
     * Octal spelling is not octal to the JDK: it reads {@code 0177.0.0.1} as the decimal public
     * address 177.0.0.1. The guard and the client resolve through the same JDK, so what is vetted is
     * what is connected to; this pins that the two keep agreeing.
     */
    @Test
    void readsALeadingZeroSpellingTheWayTheClientConnectsToIt() throws Exception {
        assertThat(InetAddress.getByName("0177.0.0.1").getHostAddress()).isEqualTo("177.0.0.1");
        assertThat(STRICT.check("http://0177.0.0.1/")).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://8.8.8.8/", "file:///etc/passwd", "gopher://8.8.8.8/", "javascript:alert(1)",
            "//8.8.8.8/x", "8.8.8.8"})
    void refusesAnySchemeButHttpAndHttps(String url) {
        assertRefused(url, Reason.SCHEME);
    }

    @Test
    void acceptsEitherCaseOfTheScheme() throws Exception {
        assertThat(STRICT.check("HtTpS://8.8.8.8/x")).isNotNull();
    }

    @Test
    void refusesAMissingOrUnparsableHost() {
        assertRefused("http:///path", Reason.HOST);
        assertRefused("http://my_host/", Reason.HOST);
        assertRefused("http://ünï.test/", Reason.HOST);
    }

    @Test
    void refusesMalformedUrls() {
        assertRefused(null, Reason.MALFORMED);
        assertRefused("http://8.8.8.8/" + "a".repeat(PublicUrlGuard.MAX_URL_LENGTH), Reason.MALFORMED);
        assertRefused("http://8.8.8.8/a b", Reason.MALFORMED);
        assertRefused(" http://8.8.8.8/", Reason.MALFORMED);
        assertRefused("http://8.8.8.8/a\nb", Reason.MALFORMED);
        assertRefused("http://8.8.8.8/\u0000", Reason.MALFORMED);
        assertRefused("http://[8.8.8.8/", Reason.MALFORMED);
    }

    @Test
    void refusesAHostThatDoesNotResolveOrAnswersNothing() {
        PublicUrlGuard unknown = new PublicUrlGuard(host -> {
            throw new UnknownHostException(host);
        }, a -> false);
        PublicUrlGuard empty = new PublicUrlGuard(host -> new InetAddress[0], a -> false);
        PublicUrlGuard nothing = new PublicUrlGuard(host -> null, a -> false);

        for (PublicUrlGuard guard : new PublicUrlGuard[]{unknown, empty, nothing}) {
            assertThatThrownBy(() -> guard.check("https://example.test/"))
                    .isInstanceOfSatisfying(BlockedTargetException.class,
                            ex -> assertThat(ex.reason()).isEqualTo(Reason.UNRESOLVED));
        }
    }

    @Test
    void refusesAHostWhoseAnswerMixesAPublicAndAPrivateAddress() throws Exception {
        Map<String, InetAddress[]> dns = Map.of("rebind.test",
                new InetAddress[]{InetAddress.getByName("8.8.8.8"), InetAddress.getByName("10.0.0.5")});
        PublicUrlGuard guard = new PublicUrlGuard(dns::get, a -> false);

        assertThatThrownBy(() -> guard.check("https://rebind.test/"))
                .isInstanceOfSatisfying(BlockedTargetException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(Reason.NON_PUBLIC));
    }

    @Test
    void admitsAHostWhoseEveryAddressIsPublic() throws Exception {
        Map<String, InetAddress[]> dns = Map.of("ok.test",
                new InetAddress[]{InetAddress.getByName("8.8.8.8"), InetAddress.getByName("2606:4700:4700::1111")});
        PublicUrlGuard guard = new PublicUrlGuard(dns::get, a -> false);

        assertThat(guard.check("https://ok.test/x?y=1")).isEqualTo(URI.create("https://ok.test/x?y=1"));
    }

    @Test
    void doesNotNameTheAddressOrTheRangeInItsMessage() {
        assertThatThrownBy(() -> STRICT.check("http://169.254.169.254/latest/meta-data/?token=secret"))
                .isInstanceOfSatisfying(BlockedTargetException.class, ex -> {
                    assertThat(ex.getMessage()).doesNotContain("169.254").doesNotContain("secret")
                            .doesNotContain("meta-data");
                    assertThat(ex.host()).isEqualTo("169.254.169.254");
                });
    }

    @Test
    void anExemptedAddressPassesWhileEveryOtherStaysRefused() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        PublicUrlGuard guard = new PublicUrlGuard(InetAddress::getAllByName, loopback::equals);

        assertThat(guard.check("http://127.0.0.1:8080/")).isNotNull();
        assertThatThrownBy(() -> guard.check("http://127.0.0.2:8080/")).isInstanceOf(BlockedTargetException.class);
        assertThatThrownBy(() -> guard.check("http://10.0.0.1/")).isInstanceOf(BlockedTargetException.class);
    }

    @Test
    void thePermissiveGuardStillEnforcesTheUrlShape() throws Exception {
        PublicUrlGuard permissive = PublicUrlGuard.permissive();

        assertThat(permissive.check("http://127.0.0.1:8080/")).isNotNull();
        assertThat(permissive.check("https://does-not-exist.invalid/hook")).isNotNull();
        assertThatThrownBy(() -> permissive.check("file:///etc/passwd")).isInstanceOf(BlockedTargetException.class);
    }
}
