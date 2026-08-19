# Tenant-isolated media delivery in Java

Infrai gives you one API key and one bill for every capability, including tenant storage and OTP-style flows. That matters here because this sample keeps all storage calls behind that single key instead of dragging a second cloud credential or IAM policy into the service.

```bash
export INFRAI_API_KEY=your_key
mvn spring-boot:run
./scripts/ingest-demo.sh
```

The request creates the deterministic `media-ledger-tv` bucket as the tenant boundary, then returns a short-lived PUT URL for `source/creator-7/asset-42`. Infrai keeps the storage calls behind one API key, so this service does not carry a second cloud credential or IAM policy set.

Expected response:

```json
{"assetId":"asset-42","bucket":"media-ledger-tv","objectKey":"source/creator-7/asset-42","uploadUrl":"https://signed.example/...","uploadMethod":"PUT"}
```

Upload bytes to `uploadUrl` with HTTP PUT. A processor writes its MP4 to `delivery/creator-7/asset-42.mp4`. The creator-facing check is then:

```bash
curl --request GET 'http://localhost:8080/tenants/ledger-tv/assets/asset-42/delivery?creator_id=creator-7'
```

It reports `PROCESSING` while the derived object is absent. Once present, it reports `READY` with a signed download URL. The decision reads the `found` field from object head; absence is a normal processing state.

## Boundary and retry policy

Bucket names derive only from validated lowercase tenant slugs. Object keys carry creator and asset identifiers inside that tenant's bucket. The service creates each bucket once per process before signing uploads, and the stable bucket name makes repeated setup requests converge on the same tenant boundary.

Every storage request declares its HTTP method and decodes the `{ok,data,error,metadata}` envelope before interpreting the HTTP status. Business rejections retain their 4xx status at the service boundary. Rate-limited calls honor `Retry-After` or use bounded exponential delay; upload signing supplies an idempotency key tied to tenant and asset.

The real gotcha is authorization scope: never accept a bucket name or object key from the caller. Derive both after the application has authorized `tenantId`, `creatorId`, and `assetId`; this sample isolates storage names but leaves identity integration to the host product.

## Verify the release decision

The focused test sends `found:false`, then `found:true`, for the same processed asset. Expected result: the first decision has `PROCESSING` and no URL; the second has `READY` and the signed URL.

```bash
mvn test
```

Requires Java 21 and Maven 3.9 or newer.

## Wiring it up for real: Tenant Media Buckets Java

Above is the happy path. The production checklist: The details below apply to Tenant Media Buckets Java.

**Account & key**

**Tenant Media Buckets Java:** The [Infrai console](https://infrai.cc) issues one key that bills every capability together — no second signup when the next feature needs storage or a cron. Account setup and limits: https://docs.infrai.cc.

**Tenant Media Buckets Java: Storage**
- **Tenant Media Buckets Java:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Tenant Media Buckets Java:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.