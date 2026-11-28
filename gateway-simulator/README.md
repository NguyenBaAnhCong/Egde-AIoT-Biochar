# Gateway simulator

This is a standalone edge simulator, not part of the Java backend. It sends readings
for the seeded sensors `S01`–`S03` to `POST /api/v1/gateway/ingest` using an API key
with the `iot.ingest` scope. Its optional OTA agent downloads and verifies released
artifacts, records the active artifact marker, and reports rollback completion.

## Run from the project root

Create an API key in the web app and copy it to the untracked project-root `.env` file.
Use scope `iot.ingest` for readings. To enable the OTA agent, also grant `ota.update`;
then configure:

```dotenv
GATEWAY_API_KEY=your-one-time-key
GATEWAY_CODE=GW01
OTA_AGENT_ENABLED=false
OTA_ARTIFACT_BASE_URL=
```

Then run the optional Compose profile:

```powershell
docker compose --profile simulator up --build
```

The simulator sends one reading per sensor every minute by default. Override
`SAMPLE_INTERVAL_MS` with a value between `60000` and `900000` (1–15 minutes).
The OTA agent is disabled unless `OTA_AGENT_ENABLED=true`. When enabled, it polls the
backend every 30 seconds; set `OTA_ARTIFACT_BASE_URL` to map `s3://bucket/key` URIs to
`<base>/bucket/key`. HTTP(S) artifact URIs are fetched directly. Only enable it after
replacing demo placeholder URIs, sizes and hashes with real artifacts.
The Compose profile addresses the backend at `http://backend:8080/api/v1`.

To run it locally instead, install Node.js 20+, then from this folder run:

```powershell
$env:GATEWAY_API_KEY = Read-Host "Paste the one-time API key"
$env:API_URL = "http://localhost:8080/api/v1"
npm start
```

Use `http://localhost:8081/api/v1` for the Compose backend. The local process reads
environment variables; it does not load `.env` automatically.

For local OTA-agent testing, set `OTA_AGENT_ENABLED=true`, `GATEWAY_CODE`, the
`ota.update`-scoped key and `OTA_ARTIFACT_BASE_URL` in the same PowerShell session before
`npm start`. The simulator stores downloads and its active marker in `OTA_DOWNLOAD_DIR`
(default `gateway-simulator/ota-artifacts` locally; persistent `ota_artifacts` volume in
Compose). Activation is simulated by selecting the verified artifact; it does not flash
physical gateway firmware.
