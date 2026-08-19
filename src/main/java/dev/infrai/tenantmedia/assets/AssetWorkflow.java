package dev.infrai.tenantmedia.assets;

import com.fasterxml.jackson.databind.JsonNode;
import dev.infrai.tenantmedia.config.InfraiProperties;
import dev.infrai.tenantmedia.storage.InfraiStorageClient;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public final class AssetWorkflow {
    private final InfraiStorageClient storage;
    private final int expiry;
    private final Set<String> preparedBuckets = ConcurrentHashMap.newKeySet();

    public AssetWorkflow(InfraiStorageClient storage, InfraiProperties config) {
        this.storage = storage;
        this.expiry = config.presignSeconds();
    }

    public IngestionTicket begin(IngestionCommand command) {
        String bucket = bucketFor(command.tenantId());
        if (preparedBuckets.add(bucket)) {
            storage.createBucket(bucket);
        }
        String sourceKey = "source/" + command.creatorId() + "/" + command.assetId();
        JsonNode signed = storage.presign(bucket, sourceKey, Map.of(
                "op", "put",
                "expires_seconds", expiry,
                "content_type", command.contentType(),
                "max_bytes", command.maxBytes(),
                "idempotency_key", command.tenantId() + ":ingest:" + command.assetId()));
        return new IngestionTicket(command.assetId(), bucket, sourceKey, signed.path("url").asText(), "PUT");
    }

    public DeliveryDecision delivery(DeliveryQuery query) {
        String bucket = bucketFor(query.tenantId());
        String outputKey = "delivery/" + query.creatorId() + "/" + query.assetId() + ".mp4";
        JsonNode state = storage.head(bucket, outputKey);
        if (!state.path("found").asBoolean()) {
            return new DeliveryDecision(query.assetId(), "PROCESSING", null);
        }
        JsonNode signed = storage.presign(bucket, outputKey, Map.of(
                "op", "get",
                "expires_seconds", expiry,
                "response_disposition", "attachment"));
        return new DeliveryDecision(query.assetId(), "READY", signed.path("url").asText());
    }

    static String bucketFor(String tenantId) {
        if (!tenantId.matches("[a-z0-9][a-z0-9-]{2,30}")) throw new IllegalArgumentException("tenant_id must be a lowercase slug");
        return "media-" + tenantId;
    }

    public record IngestionCommand(String tenantId, String creatorId, String assetId, String contentType, long maxBytes) {}
    public record IngestionTicket(String assetId, String bucket, String objectKey, String uploadUrl, String uploadMethod) {}
    public record DeliveryQuery(String tenantId, String creatorId, String assetId) {}
    public record DeliveryDecision(String assetId, String status, String downloadUrl) {}
}
