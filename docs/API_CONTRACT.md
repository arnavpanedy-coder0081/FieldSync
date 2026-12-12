# FieldSync Backend API Contract

FieldSync implements a real OkHttp REST client (`FieldSyncApiClient`) designed against the contract below. **No server is bundled in this repository**; configure your HTTPS server URL and Bearer token in **Settings -> Backend Sync & Authentication**.

## Base Requirements

- **Transport**: HTTPS (`https://...`) enforced by `network_security_config.xml` and `InputSanitizer`. (`http://localhost`, `127.0.0.1`, and `10.0.2.2` are allowed only in `debug` builds for local development.)
- **Authentication**: `Authorization: Bearer <token>` header on all endpoints.
- **Idempotency**: `Idempotency-Key: <uuid>` header on all `POST` writes so retries after network drops never create duplicate server records.

---

## 1. Health Check

`GET /api/v1/health`

**Response `200 OK`**
```json
{
  "status": "ok",
  "version": "1.0.0"
}
```

---

## 2. Upload Attachment (Multipart)

Uploaded prior to record submission so the record payload can reference `remoteUrl` and verify integrity via `X-Content-SHA256`.

`POST /api/v1/attachments`

**Headers**
- `Authorization: Bearer <token>`
- `Idempotency-Key: <recordIdempotencyKey>_<attachmentId>`
- `X-Content-SHA256: <hex_sha256>`
- `Content-Type: multipart/form-data`

**Form Fields**
- `attachmentId`: UUID string
- `recordId`: UUID string
- `fieldId`: Form field ID
- `type`: `PHOTO` | `AUDIO` | `SIGNATURE`
- `sha256`: Hex SHA-256 checksum
- `file`: Binary file (`image/jpeg`, `audio/mp4`, `image/png`)

**Response `200 OK` / `201 Created`**
```json
{
  "attachmentId": "att-123",
  "url": "https://cdn.example.org/attachments/att-123.jpg"
}
```

---

## 3. Submit Survey Record

`POST /api/v1/submissions`

**Headers**
- `Authorization: Bearer <token>`
- `Content-Type: application/json; charset=utf-8`
- `Idempotency-Key: <idempotencyKey>`
- `X-Client-Version: <clientVersion>`

**Request Body**
```json
{
  "recordId": "8f7e6d5c-4b3a-2109-8765-43210fedcba9",
  "formId": "form_crop_inspection",
  "formTitle": "Crop health check",
  "formVersion": 1,
  "idempotencyKey": "c1f3a892-6e45-4c11-9c2d-0f1e2d3c4b5a",
  "clientVersion": 2,
  "baseServerVersion": 0,
  "createdByWorker": "Field worker",
  "createdAt": 1765540000000,
  "updatedAt": 1765540120000,
  "answers": {
    "f_plot_name": "North Field - Sector A",
    "f_crop_type": "Wheat",
    "f_health_rating": "4"
  },
  "attachments": [
    {
      "attachmentId": "att-123",
      "fieldId": "f_photo",
      "type": "PHOTO",
      "mimeType": "image/jpeg",
      "sizeBytes": 248192,
      "sha256Checksum": "e3b0c44298fc1c149afbf4c8996fb924...",
      "remoteUrl": "https://cdn.example.org/attachments/att-123.jpg"
    }
  ]
}
```

### Server Responses & Client Behavior

| HTTP Code | Meaning | Client Behavior |
|---|---|---|
| `200` / `201` | Accepted / Deduplicated | Marks record `SYNCED`, updates `serverVersion` and `lastSyncedAt`, removes from `sync_queue`, appends `SYNC_SUCCEEDED` to `submission_history`. |
| `409 Conflict` | Version mismatch (`baseServerVersion` stale) | Stores `serverRecord` in encrypted conflict payload. Applies configured policy (`MANUAL` side-by-side resolution, `CLIENT_WINS`, or `SERVER_WINS`). |
| `401` / `403` | Invalid/expired token or unauthorized | Marks operation `SYNC_ERROR` (non-retryable until user updates token). |
| `400` / `422` | Server schema/validation failure | Marks operation `SYNC_ERROR` with server `message` (non-retryable). |
| `408` / `429` / `5xx` / IO | Transient failure | Schedules exponential backoff retry (`BackoffCalculator`, base 5s, max 300s, up to 5 attempts) + `WorkManager` background sync. |

**`200` / `201` Response Body**
```json
{
  "serverVersion": 3,
  "syncedAt": 1765540125000
}
```

**`409 Conflict` Response Body**
```json
{
  "serverVersion": 4,
  "message": "Record was updated by another supervisor at v4.",
  "serverRecord": {
    "serverVersion": 4,
    "answers": {
      "f_plot_name": "North Field - Sector A (Verified)",
      "f_crop_type": "Wheat",
      "f_health_rating": "5"
    }
  }
}
```
