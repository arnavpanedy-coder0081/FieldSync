# How to Use FieldSync (Offline & HTTPS Sync)

## 1. Using FieldSync Completely Offline (Default)

Out of the box, FieldSync stores everything locally in an encrypted Room SQLite database (`fieldsync_room.db`) and private attachment storage (`files/attachments/`):

1. **Home**: View pending drafts, submitted records, and sync status.
2. **Surveys**: Search or filter templates by category, tap **Start Survey**, or tap **Build Form** to create custom checklists with text, numbers, date pickers, star ratings, choices, photos, voice notes, and finger-drawn signatures.
3. **Drafts**: Surveys auto-save on every answer and when pressing Back. Resume anytime.
4. **Records (`Submitted`)**: Search/filter completed records, tap any record to view answers, attachments, and submission timeline, or tap **Save CSV / Save JSON / Share** to export data.

---

## 2. Connecting to an HTTPS Sync Backend

FieldSync enforces **HTTPS** (`https://`) for server synchronization (`network_security_config.xml` + `InputSanitizer`).

### Option A: Use Your Own HTTPS Server
Deploy any backend implementing [docs/API_CONTRACT.md](API_CONTRACT.md) behind HTTPS (e.g., Caddy, Nginx, Cloud Run, Cloudflare Tunnel, or API Gateway).

### Option B: Run the Included Reference HTTPS Server Locally
1. Generate a local TLS certificate (or use a trusted domain certificate):
   ```bash
   openssl req -x509 -newkey rsa:2048 -keyout key.pem -out cert.pem -days 30 -nodes -subj "/CN=10.0.2.2"
   ```
2. Start the reference server with an API token in an environment variable (never hardcode secrets):
   ```powershell
   $env:FIELDSYNC_API_TOKEN = "your-secret-token"
   python backend/reference_server.py --host 0.0.0.0 --port 8443 --cert cert.pem --key key.pem
   ```
   *(Note: For a self-signed certificate on an Android device/emulator, install `cert.pem` as a user CA certificate in Android Settings for `debug` builds, or terminate TLS with a publicly trusted domain certificate such as Let's Encrypt / Cloudflare.)*

### Configure Inside the App
1. Open the **Settings** tab -> **Backend Sync & Authentication**.
2. Enter your **`https://...`** Server Base URL and **Bearer API Token**.
3. Tap **Test Server** (verifies `GET /api/v1/health` over TLS).
4. Choose **Auto-sync when online**, **Wi-Fi only**, and your **Conflict Resolution Policy**, then tap **Save Config**.
5. Submitted records now sync automatically when online, retry with exponential backoff on transient failures, prevent duplicates via `Idempotency-Key`, and surface `409` conflicts for side-by-side resolution.
