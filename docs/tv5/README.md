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
to the project-root `.env` for Docker Compose. For a local Maven run, set the same
variables in the shell that starts the backend:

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

## API reference

Use the prefix `/api/v1/tv5` and the access token from the shared login in
`Authorization: Bearer <token>`. Successful JSON responses wrap the result in `data`.

| Method and path | Operation |
| --- | --- |
| GET `/sqi/plots`, `/sqi/configuration` | List plots and get SQI definitions, indicators and dataset options |
| GET `/sqi/scores`, `/sqi/scores/{scoreId}` | Daily scores by `plotId`, `definitionId`, `from` and `to`, or details for one score |
| GET `/sqi/comparison?definitionId=<uuid>` | Compare treatments for a definition |
| POST `/sqi/definitions`, `/sqi/definitions/{definitionId}/activate` | Create a draft or activate a calculated definition |
| POST `/sqi/calculate` | Calculate with `definition` and `dataset` UUIDs and optional boolean `label` |
| GET `/alerts`, `/alerts/summary` | Read alerts with evidence and get status counters |
| PATCH `/alerts/{alertId}`, `/recommendations/{recommendationId}` | Change status and record the authenticated actor |
| GET/POST `/alert-rules`, PUT `/alert-rules/{ruleId}` | List, create or update alert rules |
| POST `/alerts/evaluate` | Evaluate now or pass an optional ISO timestamp in `at` |
| GET `/reports`, `/reports/options`, `/reports/kpis` | View history, available filters and acceptance KPIs |
| POST `/reports` | Create a report with `type` (TECHNICAL, ECONOMIC or ENVIRONMENTAL), `format` (PDF or XLSX) and the experiment UUID in `experiment` |
| GET `/reports/{reportId}/file` | Download the generated file when it is READY |
