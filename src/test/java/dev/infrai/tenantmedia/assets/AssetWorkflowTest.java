package dev.infrai.tenantmedia.assets;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.infrai.tenantmedia.config.InfraiProperties;
import dev.infrai.tenantmedia.storage.InfraiStorageClient;
import java.net.URI;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;

final class AssetWorkflowTest {
    @Test
    void onlyReleasesDeliveryAfterProcessedObjectExists() throws Exception {
        Queue<String> responses = new ArrayDeque<>(List.of(
                "{\"ok\":true,\"data\":{\"found\":false},\"error\":null,\"metadata\":{}}",
                "{\"ok\":true,\"data\":{\"found\":true},\"error\":null,\"metadata\":{}}",
                "{\"ok\":true,\"data\":{\"url\":\"https://signed.example/movie\"},\"error\":null,\"metadata\":{}}"));
        List<String> paths = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            paths.add(exchange.getRequestURI().getPath());
            byte[] body = responses.remove().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            URI baseUrl = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            InfraiProperties config = new InfraiProperties(baseUrl, "test-key", 600, new InfraiProperties.Retry(2, 1));
            AssetWorkflow workflow = new AssetWorkflow(new InfraiStorageClient(HttpClient.newHttpClient(), new ObjectMapper(), config), config);

            var query = new AssetWorkflow.DeliveryQuery("ledger-tv", "creator-7", "asset-42");
            assertThat(workflow.delivery(query)).extracting("status", "downloadUrl").containsExactly("PROCESSING", null);
            assertThat(workflow.delivery(query)).extracting("status", "downloadUrl").containsExactly("READY", "https://signed.example/movie");

            String object = "media-ledger-tv/delivery/creator-7/asset-42.mp4";
            assertThat(paths).containsExactly(
                    "/v1/storage/object/head/" + object,
                    "/v1/storage/object/head/" + object,
                    "/v1/storage/object/presign/" + object);
        } finally {
            server.stop(0);
        }
    }
}
