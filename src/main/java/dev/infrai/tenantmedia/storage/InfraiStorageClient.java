package dev.infrai.tenantmedia.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.infrai.tenantmedia.config.InfraiProperties;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public final class InfraiStorageClient {
    private final HttpClient http;
    private final ObjectMapper json;
    private final InfraiProperties config;

    @Autowired
    public InfraiStorageClient(ObjectMapper json, InfraiProperties config) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), json, config);
    }

    public InfraiStorageClient(HttpClient http, ObjectMapper json, InfraiProperties config) {
        this.http = http;
        this.json = json;
        this.config = config;
    }

    // Canonical REST idiom: infrai.storage.bucket.create
    public void createBucket(String name) {
        call("POST", "/v1/storage/bucket/create", Map.of("name", name));
    }

    public JsonNode presign(String bucket, String key, Map<String, Object> body) {
        return call("POST", "/v1/storage/object/presign/" + segment(bucket) + "/" + path(key), body);
    }

    public JsonNode head(String bucket, String key) {
        return call("GET", "/v1/storage/object/head/" + segment(bucket) + "/" + path(key), null);
    }

    private JsonNode call(String method, String path, Object body) {
        long delay = config.retry().initialDelayMs();
        for (int attempt = 1; attempt <= config.retry().maxAttempts(); attempt++) {
            HttpResponse<String> response = send(method, path, body);
            JsonNode envelope = decode(response.body());
            if (response.statusCode() == 429 && attempt < config.retry().maxAttempts()) {
                delay = pause(response, delay);
                continue;
            }
            if (response.statusCode() >= 500) {
                throw new IllegalStateException("Infrai transport response: " + response.statusCode());
            }
            if (!envelope.path("ok").asBoolean()) {
                JsonNode error = envelope.path("error");
                throw new InfraiException(error.path("code").asText("REQUEST_REJECTED"), response.statusCode(), error);
            }
            return envelope.path("data");
        }
        throw new IllegalStateException("Retry policy exhausted");
    }

    private HttpResponse<String> send(String method, String path, Object body) {
        try {
            HttpRequest.BodyPublisher publisher = body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            HttpRequest request = HttpRequest.newBuilder(config.baseUrl().resolve(path))
                    .header("Authorization", "Bearer " + config.apiKey())
                    .header("Content-Type", "application/json")
                    .method(method, publisher)
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Storage transport failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Storage call interrupted", e);
        }
    }

    private JsonNode decode(String body) {
        try { return json.readTree(body); }
        catch (IOException e) { throw new IllegalStateException("Storage response was not JSON", e); }
    }

    private long pause(HttpResponse<?> response, long delay) {
        long wait = response.headers().firstValue("Retry-After")
                .map(value -> Long.parseLong(value) * 1000L).orElse(delay);
        try { Thread.sleep(wait); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Retry interrupted", e); }
        return Math.min(delay * 2, 5_000);
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String path(String value) {
        return java.util.Arrays.stream(value.split("/", -1)).map(InfraiStorageClient::segment)
                .collect(java.util.stream.Collectors.joining("/"));
    }
}
