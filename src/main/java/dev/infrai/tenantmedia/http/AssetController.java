package dev.infrai.tenantmedia.http;

import dev.infrai.tenantmedia.assets.AssetWorkflow;
import dev.infrai.tenantmedia.assets.AssetWorkflow.DeliveryDecision;
import dev.infrai.tenantmedia.assets.AssetWorkflow.DeliveryQuery;
import dev.infrai.tenantmedia.assets.AssetWorkflow.IngestionCommand;
import dev.infrai.tenantmedia.assets.AssetWorkflow.IngestionTicket;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tenants/{tenantId}/assets")
public final class AssetController {
    private final AssetWorkflow workflow;
    public AssetController(AssetWorkflow workflow) { this.workflow = workflow; }

    @PostMapping("/ingestions")
    public IngestionTicket begin(@PathVariable String tenantId, @RequestBody IngestionRequest request) {
        return workflow.begin(new IngestionCommand(tenantId, request.creatorId(), request.assetId(), request.contentType(), request.maxBytes()));
    }

    @GetMapping("/{assetId}/delivery")
    public DeliveryDecision delivery(@PathVariable String tenantId, @PathVariable String assetId,
                                     @RequestParam("creator_id") String creatorId) {
        return workflow.delivery(new DeliveryQuery(tenantId, creatorId, assetId));
    }

    public record IngestionRequest(String creatorId, String assetId, String contentType, long maxBytes) {}
}
