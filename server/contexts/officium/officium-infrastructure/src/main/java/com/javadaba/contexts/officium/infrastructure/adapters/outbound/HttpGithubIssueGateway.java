package com.javadaba.contexts.officium.infrastructure.adapters.outbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javadaba.contexts.officium.domain.github.GithubIssueLink;
import com.javadaba.contexts.officium.domain.ports.GithubIssueGateway;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The GitHub App talking to an issue (JAVA-2158): an RS256 App JWT, an installation token cached until five minutes
 * before it expires, then a comment, the {@code officium:*} labels and, when the card is finished, the close. Needs
 * Issues read and write on the installation.
 */
@ApplicationScoped
public class HttpGithubIssueGateway implements GithubIssueGateway {

    private static final List<String> OWN_LABELS = List.of("officium:doing", "officium:review", "officium:needs-you");
    private static final ObjectMapper JSON = new ObjectMapper();

    private record Token(String value, Instant expiresAt) {
    }

    private final String api;
    private final Optional<String> appId;
    private final Optional<String> privateKey;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<Long, Token> tokens = new ConcurrentHashMap<>();
    private volatile PrivateKey parsedKey;

    public HttpGithubIssueGateway(@ConfigProperty(name = "javadaba.officium.github.app-id") Optional<String> appId,
            @ConfigProperty(name = "javadaba.officium.github.private-key") Optional<String> privateKey,
            @ConfigProperty(name = "javadaba.officium.github.api-url", defaultValue = "https://api.github.com") String api) {
        this.api = api;
        this.appId = appId.filter(v -> !v.isBlank());
        this.privateKey = privateKey.filter(v -> !v.isBlank());
    }

    @Override
    public boolean configured() {
        return appId.isPresent() && privateKey.isPresent();
    }

    @Override
    public void sync(GithubIssueLink link, String comment, List<String> labels, String closeReason) {
        String token = token(link.installationId());
        String issue = "/repos/" + link.repo() + "/issues/" + link.number();
        call("POST", issue + "/comments", token, Map.of("body", comment));
        if (!labels.isEmpty()) {
            call("POST", issue + "/labels", token, Map.of("labels", labels));
        }
        for (String own : OWN_LABELS) {
            if (!labels.contains(own)) {
                call("DELETE", issue + "/labels/" + own.replace(":", "%3A"), token, null);
            }
        }
        if (closeReason != null) {
            call("PATCH", issue, token, Map.of("state", "closed", "state_reason", closeReason));
        }
    }

    private String token(long installationId) {
        Token cached = tokens.get(installationId);
        if (cached != null && cached.expiresAt().isAfter(Instant.now().plus(Duration.ofMinutes(5)))) {
            return cached.value();
        }
        JsonNode answer = call("POST", "/app/installations/" + installationId + "/access_tokens", jwt(), null);
        Token fresh = new Token(answer.path("token").asText(), Instant.parse(answer.path("expires_at").asText()));
        tokens.put(installationId, fresh);
        return fresh.value();
    }

    private String jwt() {
        if (appId.isEmpty() || privateKey.isEmpty()) {
            throw new GatewayException("github_app_key_missing", "the GitHub App id or private key is not configured");
        }
        long now = Instant.now().getEpochSecond();
        String signed = b64("{\"alg\":\"RS256\",\"typ\":\"JWT\"}") + "."
                + b64("{\"iat\":" + (now - 60) + ",\"exp\":" + (now + 540) + ",\"iss\":\"" + appId.get() + "\"}");
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(key());
            signature.update(signed.getBytes(StandardCharsets.US_ASCII));
            return signed + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signature.sign());
        } catch (java.security.GeneralSecurityException ex) {
            throw new GatewayException("github_app_key_invalid", ex.getClass().getSimpleName());
        }
    }

    private PrivateKey key() throws java.security.GeneralSecurityException {
        if (parsedKey == null) {
            String pem = privateKey.get().replace("\\n", "\n");
            byte[] der = Base64.getMimeDecoder()
                    .decode(pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", ""));
            if (pem.contains("BEGIN RSA PRIVATE KEY")) {
                der = pkcs8(der);
            }
            parsedKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        }
        return parsedKey;
    }

    /** GitHub hands out PKCS#1; the JDK reads PKCS#8, which is the same key under a fixed RSA header. */
    private static byte[] pkcs8(byte[] pkcs1) {
        byte[] header = {0x30, (byte) 0x82, 0, 0, 0x02, 0x01, 0x00, 0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48,
                (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00, 0x04, (byte) 0x82, 0, 0};
        int total = header.length - 4 + pkcs1.length;
        header[2] = (byte) (total >> 8);
        header[3] = (byte) total;
        header[header.length - 2] = (byte) (pkcs1.length >> 8);
        header[header.length - 1] = (byte) pkcs1.length;
        byte[] out = new byte[header.length + pkcs1.length];
        System.arraycopy(header, 0, out, 0, header.length);
        System.arraycopy(pkcs1, 0, out, header.length, pkcs1.length);
        return out;
    }

    private static String b64(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode call(String method, String path, String bearer, Object body) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(api + path))
                    .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + bearer)
                    .header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "officium")
                    .method(method, body == null
                            ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 404 && "DELETE".equals(method)) {
                return JSON.createObjectNode();
            }
            if (status == 403 || status == 404) {
                throw new GatewayException("github_issues_permission_missing", "HTTP " + status + " on " + method);
            }
            if (status >= 300) {
                throw new GatewayException("github_unavailable", "HTTP " + status + " on " + method);
            }
            return response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
        } catch (IOException ex) {
            throw new GatewayException("github_unavailable", ex.getClass().getSimpleName());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GatewayException("github_unavailable", "interrupted");
        }
    }
}
