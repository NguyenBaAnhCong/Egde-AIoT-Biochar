# TV3 — Farm, experiments, biochar and laboratory

**Status:** TV3 Farm, Experiment, Biochar and Laboratory APIs are implemented, with vanilla-JavaScript
screens integrated into the shared application. The endpoints and the three screens (05, 06, 07) were
exercised against a PostgreSQL 18 instance loaded from `database/init` and `database/seed`.

## Scope to migrate

- Farm sites, plots, crops and crop seasons.
- Experiments, treatments, treatment applications and growth stages.
- Feedstock batches, biochar batches, enrichment batches/results and traceability.
- Laboratory methods, samples, results, verification/approval/rejection, bulk actions,
  spreadsheet import and sensor-versus-lab comparison.

## Implementation constraints

- Keep the backend in Java/Spring Boot and the frontend in vanilla JavaScript.
- Reuse existing database schemas, permissions and audit behavior; verify the SQL definitions
  before implementing queries. Do not edit initialization SQL or invent migrations.
- Keep code in the shared application, organized by domain packages and feature scripts.

The scope was cross-checked against the legacy `aiot-main/docs/TV3_API.md`. Its Node.js and
React implementation instructions do not apply to this Java/vanilla-JavaScript project.

## Current implementation

The farm API is available under `/api/v1/farm` with list, detail, create, patch/put and delete
operations for sites, plots, crops and crop seasons. List endpoints support pagination and
the documented filters. The backend validates farm fields and overlapping crop-season dates,
uses `farm.read` / `farm.write`, and records writes through the shared user transaction service.

Source: [`farm`](../../backend/src/main/java/vn/aiot/biochar/modules/farm/). Focused unit tests:
[`FarmServiceTest.java`](../../backend/src/test/java/vn/aiot/biochar/modules/farm/FarmServiceTest.java).

The experiment API currently provides list, detail, create, patch/put and delete operations for
experiments, treatments, treatment applications, growth stages and plot growth stages under
`/api/v1/experiment`, with pagination and their documented filters. It validates experiment
status/date rules, control-treatment constraints, treatment application overlap/site/plot rules,
and matching crop/stage relationships. Failed biochar batches cannot be assigned. The
`/experiments/{id}/summary` route also returns per-treatment plot/application counts and actual-dose
comparison data.

The biochar API provides CRUD for feedstock batches, biochar batches, enrichment batches and
enrichment results under `/api/v1/biochar`, plus trace routes that follow biochar and enrichment
lots back to feedstock and forward to treatments and applied plots. It validates feedstock mass
allocation, production and enrichment dates, output mass, safety results and required formulas.

The laboratory API provides methods, sample and result CRUD; result verification, approval,
rejection and atomic bulk actions; a downloadable Excel template and dry-run/all-or-nothing import;
and sensor-versus-lab comparison. The UI exposes all four TV3 domains, relation-aware forms,
experiment summaries, biochar trace views, laboratory workflow actions, Excel import/template
download and sensor comparison with deviations above 15% highlighted.

Lab results are checked against `ref.parameters`: the unit must equal the parameter unit and the
value must lie within `physical_min`..`physical_max`. Results can only be edited or deleted while
`DRAFT`; the analyst cannot approve their own result; bulk actions are all-or-nothing. Excel import
(sheet `KetQua`, headers such as `Mã mẫu (sample_code)`) reports errors per row and writes nothing
unless every row is valid; `dry_run` defaults to true.

Focused service tests cover Farm, Experiment, Biochar and Laboratory validations, and
`LaboratoryControllerRoutingTest` guards the `/results/bulk/{action}` route against the single-result
routes. The complete backend test suite passes (89 tests).
