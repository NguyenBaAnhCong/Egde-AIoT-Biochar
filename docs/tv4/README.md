# TV4 — Chất lượng dữ liệu và Dataset

TV4 is implemented in the shared Java/Spring Boot backend and vanilla-JavaScript frontend.
The screens are **Chất lượng dữ liệu** and **Dataset & nhãn** in the application navigation.

## Chất lượng dữ liệu

API prefix: `/api/v1/quality`

- `GET /rules`, `POST /rules`, `PATCH /rules/{ruleId}`: list and manage QC rules.
- `POST /checks`, `GET /checks`: run sensor checks and review recent runs.
- `GET /stats`, `GET /kpis`: review data-quality statistics and acceptance KPIs.
- `GET /issues`: filter and page through quality issues.
- `POST /issues/{issueId}/confirm`, `/ignore`, `/correct`: resolve issues. Corrections
  record a reason, update the referenced sensor reading, and preserve the audit trail.
- `GET /audit`: page through data-quality audit events.

The sensor-check function applies `RANGE` and `RATE_OF_CHANGE` rules plus timestamp checks.
Migration `22_tv4_missing_sensor_dataset_guard.sql` also checks expected sensor sample slots
and records missing readings using the configured sampling interval and grace window. The UI
only offers `RANGE` and `RATE_OF_CHANGE` as configurable rule types; the migration seeds the
`MISSING_SAMPLE` rule used by the missing-reading check.

## Dataset

API prefix: `/api/v1/datasets`

- Create and list datasets; create and list dataset versions.
- Build a version with the existing `dataset.build_version` database function.
- Inspect readiness, minimum valid-observation counts, leakage groups, split distribution,
  and paged records.
- Assign expert labels to valid records in non-frozen versions.
- Freeze only a built version that meets its observation threshold and has no leaking groups.
- Export valid records from a frozen, ready version as UTF-8 CSV.

TV4 uses the existing SQL definitions and seed data in `database/init/08_data_quality.sql`,
`database/init/09_dataset.sql`, and `database/init/16_reference_data.sql`. Migration
`20_tv4_audit_soil_temperature.sql` keeps correction audit values complete for the
soil-temperature field. Migration `22_tv4_missing_sensor_dataset_guard.sql` adds missing
sample detection and enforces the dataset minimum-observation and no-leakage rules at the
database boundary. Both are applied on backend startup when migrations are enabled.

## Permissions and validation

- `data_quality.read` / `data_quality.write`
- `dataset.read` / `dataset.write`

Run the backend tests from the project root:

```powershell
mvn -f AIoT-Biochar\backend\pom.xml test
```
