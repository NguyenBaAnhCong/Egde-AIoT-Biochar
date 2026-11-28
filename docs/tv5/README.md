# TV5 — Sức khỏe đất, cảnh báo và báo cáo

TV5 is integrated into the shared Java 21/Spring Boot backend and vanilla JavaScript SPA.
The scope is taken from the team assignment and the legacy `aiot-main/tv5` workflows:

- Screen 04: view SQI by plot and version, daily history, indicator scores/weights, and
  treatment comparisons; create immutable draft definitions, calculate scores from a
  BUILT/FROZEN TV4 dataset, label eligible records, and activate a calculated definition.
- Screen 12: filter and inspect alerts/evidence, acknowledge OPEN alerts, resolve ACK alerts
  with a note, accept/reject/complete recommendations, manage alert rules, and manually
  evaluate rules.
- Screen 13: create technical, economic, and environmental reports for an experiment,
  optional treatment/season, download PDF or Excel, view report history and acceptance KPIs.
- Scheduled work: calculate SQI and assign labels for a configured BUILT dataset and evaluate
  alert rules. Optional Telegram notifications are sent only for alerts produced by the job.

## Run and open

Start PostgreSQL and the backend using the instructions in the project
[README](../../README.md), then open the shared UI at `http://localhost:8080/` (Maven) or
`http://localhost:8081/` (Docker). TV5 API endpoints are under `/api/v1/tv5`.
The existing `database/init/10_sqi.sql`, `13_alert.sql`, `14_reporting.sql` and migrations
18–19 provide the TV5 tables and calculation/evaluation functions; do not edit applied SQL.

## Scheduled jobs

Jobs are off by default to avoid changing demonstration data unexpectedly. Add the following
to the project-root `.env` to opt in:

```dotenv
TV5_JOBS_ENABLED=true
TV5_DATASET_ID=<UUID of a dataset version with status BUILT>
TV5_ALERT_INTERVAL_MS=900000
TV5_SQI_INTERVAL_MS=86400000
```

The SQI job needs an ACTIVE SQI definition and a BUILT dataset version. It calculates daily
scores and assigns labels without replacing expert labels. The alert job evaluates the
configured rules. Optional Telegram delivery requires both:

```dotenv
TV5_TELEGRAM_TOKEN=
TV5_TELEGRAM_CHAT=
```

When running in Docker, generated reports are persisted in the `tv5_reports` volume.
For local runs, reports are written under `.tv5-reports/` by default; `TV5_REPORT_DIR` can
override this path. PDF generation uses Arial on Windows or DejaVu Sans on Linux; set
`TV5_PDF_FONT` to a Unicode TTF file if the automatic font lookup does not find one.

The REST API requires the corresponding `sqi.read/write`, `alert.read/write` and
`reporting.read/write` permissions. Assigning dataset labels also requires `dataset.write`.
