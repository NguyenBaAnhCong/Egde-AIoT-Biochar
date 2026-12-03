# TV2 — IoT devices and sensors

**Status:** Implemented in the shared application; the user has confirmed both TV2 screens are currently working.

## Scope

- Device map and gateway/node/sensor inventory.
- Sensor readings and monitoring filters.
- Device inventory, readings, and node-config GET endpoints accept the read-only
  `iot.read` API-key scope; gateway reading ingestion uses `iot.ingest`.
- Sensor configuration and calibration workflows.

## Integrated code

- Backend: [`devices`](../../backend/src/main/java/vn/aiot/biochar/modules/devices/), [`gateway`](../../backend/src/main/java/vn/aiot/biochar/modules/gateway/) and [`calibration`](../../backend/src/main/java/vn/aiot/biochar/modules/calibration/).
- Frontend: [`app.js`](../../backend/src/main/resources/static/assets/js/app.js) and [`dashboard.css`](../../backend/src/main/resources/static/assets/css/dashboard.css).
- Database schema: `database/init/05_iot.sql` and related calibration tables.
- Optional edge simulator: [`gateway-simulator`](../../gateway-simulator/README.md).

The application code is not duplicated into this documentation folder. Keep source organized by
feature domain in the shared app.
