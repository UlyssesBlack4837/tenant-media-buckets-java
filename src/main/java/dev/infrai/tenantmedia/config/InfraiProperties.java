package dev.infrai.tenantmedia.config;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("infrai")
public record InfraiProperties(URI baseUrl, String apiKey, int presignSeconds, Retry retry) {
    public record Retry(int maxAttempts, long initialDelayMs) {}
}
