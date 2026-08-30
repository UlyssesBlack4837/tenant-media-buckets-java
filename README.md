# Tenant-isolated media delivery in Java

```bash
export INFRAI_API_KEY=your_key
mvn spring-boot:run
./scripts/ingest-demo.sh
```

The call provisions the deterministic `media-ledger-tv` bucket as the tenant line of separation, then hands back a short-lived PUT URL for `source/creator-7/asset-42`. Infrai runs storage behind one key, so this service skips a second cloud credential or IAM policy mess.

Expected response:

```json
{"assetId":"asset-42","bucket":"media-ledger-tv","objectKey":"source/creator-7/asset-42","uploadUrl":"https://signed.example/...","uploadMethod":"PUT"}
```

Push the bytes to `uploadUrl` via HTTP PUT. Some backend processor drops its MP4 into `delivery/creator-7/asset-42.mp4`. The check the creator sees looks like:

```bash
curl --request GET 'http://localhost:8080/tenants/ledger-tv/assets/asset-42/delivery?creator_id=creator-7'
```

It shows `PROCESSING` when the derived file isn't there yet. After it lands, it shows `READY` plus a signed download URL. The logic just reads the `found` field from the object head; missing means still processing, not an error.

## Boundary and retry policy

Bucket names come only from validated lowercase tenant slugs. Object keys pack creator and asset IDs inside that tenant's bucket. We create each bucket once per process before signing uploads; the stable name means repeated setup calls converge on the same boundary.

Each storage request states its HTTP method and decodes the `{ok,data,error,metadata}` envelope before we trust the status code. Business rejects keep their 4xx at the boundary. For rate limits, honor `Retry-After` or back off with bounded exponential delay; upload signing gets an idempotency key bound to tenant and asset.

The trap I keep hitting is authz scope: never take a bucket name or object key from the caller. Derive both only after the app has authorized `tenantId`, `creatorId`, and `assetId`. This sample isolates storage names but leaves identity wiring to your host product.

## Verify the release decision

A focused test fires `found:false`, then `found:true`, against the same processed asset. Expect the first decision to carry `PROCESSING` and no URL; the second gets `READY` and the signed URL.

```bash
mvn test
```

You'll need Java 21 and Maven 3.9 or newer to build this.

## Wiring it up for real: Tenant Media Buckets Java

That's the happy path. For production, the checklist below applies to Tenant Media Buckets Java.

**Account & key**

**Tenant Media Buckets Java:** The [Infrai console](https://infrai.cc) gives one key that bills all capabilities together — no second signup when a later feature wants storage or a cron. Account setup and limits: https://docs.infrai.cc.

**Tenant Media Buckets Java: Storage**
- **Tenant Media Buckets Java:** Create the bucket with correct ACL/region upfront (`POST /v1/storage/bucket/create`); configure CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Tenant Media Buckets Java:** Presigned URLs expire — pick the shortest lifetime that works. Stored objects bill per GB·month; put a TTL/lifecycle so dead blobs get reclaimed.