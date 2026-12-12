package com.javadaba.platform.http;

import com.javadaba.platform.http.BlockedTargetException.Reason;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two fakes: the guard exempts only 127.0.0.1, so the first server plays "a public host" and the
 * second plays "the internal host it redirects to", on the wildcard address 0.0.0.0. It is as
 * non-public (0.0.0.0/8) as 127.0.0.2 was, and both JDK clients reach it as localhost; unlike
 * 127.0.0.2, which only Linux binds: macOS's loopback has no address but 127.0.0.1.
 */
class GuardedHttpTest {

    private static final String INTERNAL = "0.0.0.0";

    private HttpServer publicFake;
    private HttpServer internalFake;
    private final AtomicInteger publicHits = new AtomicInteger();
    private final AtomicInteger internalHits = new AtomicInteger();

    @BeforeEach
    void startServers() throws Exception {
        publicFake = server("127.0.0.1", publicHits);
        internalFake = server(INTERNAL, internalHits);
        publicFake.start();
        internalFake.start();
    }

    @AfterEach
    void stopServers() {
        publicFake.stop(0);
        internalFake.stop(0);
    }

    private static HttpServer server(String address, AtomicInteger hits) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(address), 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            exchange.sendResponseHeaders(200, 2);
            exchange.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        return server;
    }

    private String publicUrl(String path) {
        return "http://127.0.0.1:" + publicFake.getAddress().getPort() + path;
    }

    private String internalUrl(String path) {
        return "http://" + INTERNAL + ":" + internalFake.getAddress().getPort() + path;
    }

    private void redirect(String path, int status, String location) {
        publicFake.createContext(path, exchange -> {
            publicHits.incrementAndGet();
            exchange.getResponseHeaders().add("Location", location);
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
    }

    private GuardedHttp http(boolean follow) throws Exception {
        InetAddress exempt = InetAddress.getByName("127.0.0.1");
        PublicUrlGuard guard = new PublicUrlGuard(InetAddress::getAllByName, exempt::equals);
        return new GuardedHttp(guard, Duration.ofSeconds(2), follow);
    }

    private static HttpRequest get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
    }

    private Reason refusalOf(String url, boolean follow) throws Exception {
        GuardedHttp http = http(follow);
        try {
            http.send(get(url), HttpResponse.BodyHandlers.ofString());
        } catch (BlockedTargetException ex) {
            return ex.reason();
        }
        throw new AssertionError("expected a refusal for " + url);
    }

    @Test
    void sendsToAClearedTarget() throws Exception {
        HttpResponse<String> response = http(true).send(get(publicUrl("/x")), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("ok");
    }

    @Test
    void connectsToNothingWhenTheFirstTargetIsRefused() throws Exception {
        assertThat(refusalOf(internalUrl("/x"), true)).isEqualTo(Reason.NON_PUBLIC);
        assertThat(internalHits).hasValue(0);
    }

    @Test
    void followsARelativeRedirectInsideTheSameHost() throws Exception {
        redirect("/old", 302, "/new");

        HttpResponse<String> response = http(true).send(get(publicUrl("/old")), HttpResponse.BodyHandlers.ofString());

        assertThat(response.body()).isEqualTo("ok");
        assertThat(response.uri().getPath()).isEqualTo("/new");
    }

    @Test
    void refusesARedirectToAnInternalHostWithoutConnecting() throws Exception {
        redirect("/hop", 302, internalUrl("/secret"));

        assertThat(refusalOf(publicUrl("/hop"), true)).isEqualTo(Reason.NON_PUBLIC);
        assertThat(internalHits).hasValue(0);
        assertThat(publicHits).hasValue(1);
    }

    @Test
    void refusesASchemeRelativeRedirectToAnInternalHost() throws Exception {
        redirect("/hop", 301, "//" + INTERNAL + ":" + internalFake.getAddress().getPort() + "/secret");

        assertThat(refusalOf(publicUrl("/hop"), true)).isEqualTo(Reason.NON_PUBLIC);
        assertThat(internalHits).hasValue(0);
    }

    @Test
    void refusesEveryRedirectStatusThatLeadsInward() throws Exception {
        for (int status : new int[]{301, 302, 303, 307, 308}) {
            redirect("/s" + status, status, internalUrl("/secret"));

            assertThat(refusalOf(publicUrl("/s" + status), true)).isEqualTo(Reason.NON_PUBLIC);
        }
        assertThat(internalHits).hasValue(0);
    }

    @Test
    void refusesAFileOrMalformedLocation() throws Exception {
        redirect("/file", 302, "file:///etc/passwd");
        redirect("/bad", 302, "http://[bad");

        assertThat(refusalOf(publicUrl("/file"), true)).isEqualTo(Reason.SCHEME);
        assertThat(refusalOf(publicUrl("/bad"), true)).isEqualTo(Reason.BAD_REDIRECT);
    }

    @Test
    void stopsALoopAtTheHopCap() throws Exception {
        redirect("/loop", 302, "/loop");

        assertThat(refusalOf(publicUrl("/loop"), true)).isEqualTo(Reason.TOO_MANY_REDIRECTS);
        assertThat(publicHits).hasValue(GuardedHttp.MAX_HOPS + 1);
    }

    @Test
    void returnsTheRedirectAsAnAnswerWhenFollowingIsOff() throws Exception {
        redirect("/hop", 302, internalUrl("/secret"));

        HttpResponse<String> response = http(false).send(get(publicUrl("/hop")), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(internalHits).hasValue(0);
    }

    @Test
    void neverFollowsARedirectOfAPost() throws Exception {
        redirect("/hop", 307, publicUrl("/other"));
        HttpRequest post = HttpRequest.newBuilder(URI.create(publicUrl("/hop")))
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build();

        HttpResponse<String> response = http(true).send(post, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(307);
        assertThat(publicHits).hasValue(1);
    }

    @Test
    void anUnresolvableHostIsRefusedBeforeAnyConnection() {
        assertThatThrownBy(
                () -> http(true).send(get("http://does-not-exist.invalid/"), HttpResponse.BodyHandlers.ofString()))
                .isInstanceOfSatisfying(BlockedTargetException.class,
                        ex -> assertThat(ex.reason()).isEqualTo(Reason.UNRESOLVED));
    }
}
