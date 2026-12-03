# Edge-AIoT Biochar: AIoT Platform for Soil Health and Biochar

An academic AIoT platform prototype for monitoring soil and biochar workflows, managing sensor
data, evaluating data quality, and supporting embedded machine-learning models and
over-the-air (OTA) updates.

The application combines a Java backend with a lightweight browser interface. Optional edge
components support simulated gateway ingestion and ML experimentation.

> **Simulation scope:** readings, dashboard metrics, ML examples, and gateway/OTA workflows use
> simulated or demo data. This project has not been validated with physical sensor hardware or
> field measurements; demo results must not be presented as field validation.

## Technology

- **Backend:** Java 21, Spring Boot 4.1.1, Maven, JDBC
- **Database:** PostgreSQL 16
- **Frontend:** static HTML, CSS, and vanilla JavaScript served by Spring Boot
- **Optional gateway simulator:** Node.js 20+
- **Optional ML tooling and edge runtime:** Python, Jupyter, and TensorFlow Lite
- **Deployment:** Docker Compose

The business API is implemented in Java. The gateway simulator and ML assets are separate
optional components; neither is a Node.js backend for the application.

## Features

| Area | Capabilities |
|---|---|
| Identity and operations | Authentication, users, roles, permissions, API keys, audit logs, reference data, dashboard, and system status |
| IoT devices | Gateway and sensor inventory, reading ingestion and monitoring, device configuration, and calibration workflows |
| Farm and experiments | Farm sites, plots, crops, seasons, experiments, treatments, and growth stages |
| Biochar and laboratory | Feedstock and biochar batches, enrichment, traceability, lab samples and results, verification, and spreadsheet workflows |
| Data quality and datasets | Quality rules and checks, issue resolution, dataset versions, expert labels, readiness checks, and CSV export |
| Soil health and reporting | Versioned Soil Quality Index (SQI), alerts, recommendations, technical/economic/environmental reports, and optional scheduled jobs |
| Embedded ML and OTA | Model registry, evaluation metrics, acceptance and approval, inference history, OTA packages and deployments, progress, and rollback |

### API overview

All application APIs use the `/api/v1` prefix.

| Domain | API prefix |
|---|---|
| Health | `/api/v1/health` |
| Authentication and administration | `/api/v1/auth`, `/api/v1/users`, `/api/v1/roles`, `/api/v1/api-keys`, `/api/v1/audit` |
| Devices, gateways, and calibration | `/api/v1/devices`, `/api/v1/gateway`, `/api/v1/calibration` |
| Farm, experiments, biochar, and laboratory | `/api/v1/farm`, `/api/v1/experiment`, `/api/v1/biochar`, `/api/v1/laboratory` |
| Data quality and datasets | `/api/v1/quality`, `/api/v1/datasets` |
| SQI, alerts, and reports | `/api/v1/tv5` |
| ML registry and inference | `/api/v1/ml` |
| OTA packages and deployments | `/api/v1/ota` |

The web application uses authenticated user permissions. Gateway ingestion and optional
agent operations use API keys with the required scopes.

## Quick start

### Prerequisites

- Docker Desktop with Docker Compose
- Java 21 and Maven 3.9+ for running the backend outside Docker
- Node.js 20+ only if running the optional gateway simulator locally
- Python and Jupyter only if using the ML notebooks or edge runtime

### Run the full application with Docker

Run these commands from the repository root in PowerShell:

```powershell
if (-not (Test-Path .env)) {
    Copy-Item .env.example .env
}
```

Edit `.env` before use: set a private `JWT_SECRET` of at least 32 characters and change
development database and user passwords. Keep `.env` out of version control.

Build and start PostgreSQL and the backend:

```powershell
docker compose up -d --build backend
docker compose ps
```

Open the application at <http://localhost:8081/>. The health endpoint is
<http://localhost:8081/api/v1/health>.

The database is exposed on host port `5433` by default. The application container connects to
PostgreSQL on its internal port `5432`.

### Run the backend locally with Maven

Docker can provide PostgreSQL while Maven runs the Java application on host port `8080`:

```powershell
docker compose up -d db
mvn -f backend/pom.xml spring-boot:run
```

Open <http://localhost:8080/>. Stop the Maven process with **Ctrl+C** in its terminal.
Run Maven from the repository root so the backend loads the project-root `.env` file.

### Run on both ports

To run the Docker backend on `8081` and the local Maven backend on `8080`, start Docker first:

```powershell
docker compose up -d --build backend
```

Then, in a second terminal at the repository root:

```powershell
mvn -f backend/pom.xml spring-boot:run
```

Both backends use the same PostgreSQL database when configured with the same project `.env`.
Ensure ports `8080`, `8081`, and `5433` are available.

## Optional gateway simulator

The simulator sends readings to the Java API. Its OTA agent is disabled by default.
Create an API key in the application and set `GATEWAY_API_KEY` in `.env` with the
`iot.ingest` scope. To enable OTA operations, the key also needs `ota.update`.

Start the simulator profile with:

```powershell
docker compose --profile simulator up -d --build
```

Only enable `OTA_AGENT_ENABLED=true` after configuring an artifact host and replacing demo
artifact URIs, sizes, and SHA-256 values with real artifacts. The included agent verifies
downloads and simulates activation; it does not flash physical hardware.

See the [gateway simulator guide](gateway-simulator/README.md) for local setup and configuration.

## Database and migrations

- Initialization SQL is in `database/init/`; development seed data is in `database/seed/`.
- The Compose database persists in the `aiot_biochar_java_pgdata` named volume.
- Pending migrations in `database/migrations/` are applied by the backend when
  `APP_MIGRATIONS_ENABLED=true`.
- Do not edit migrations that have already been applied. Add a new migration for schema changes.
- `docker compose down` stops and removes containers but keeps named volumes.
  **`docker compose down -v` deletes the database volume and its data.**

Development seed accounts and example credentials are for local testing only. Set
`SEED_DEV_PASSWORDS=false` outside development; do not use the example credentials or
secrets in production.

## Tests and validation

Run these commands from the repository root. Start the local PostgreSQL service first when a
test needs the project database:

```powershell
docker compose up -d db
docker compose ps
```

Run the complete Java backend test suite:

```powershell
mvn -f .\backend\pom.xml test
```

Check syntax for the browser JavaScript modules:

```powershell
Get-ChildItem .\backend\src\main\resources\static\assets\js\*.js | ForEach-Object {
    node --check $_.FullName
    if ($LASTEXITCODE -ne 0) {
        throw "JavaScript syntax check failed: $($_.FullName)"
    }
}
```

Run the gateway simulator unit tests:

```powershell
Push-Location .\gateway-simulator
npm test
Pop-Location
```

Run the database regression scripts after migrations and demo seed data are available. These
scripts use transactions and roll back their test changes; run them only against a local
development database:

```powershell
$databaseTests = @(
    '.\database\tests\21_tv6_ml_ota_rules_test.sql',
    '.\database\tests\22_tv4_missing_sensor_dataset_guard_test.sql',
    '.\database\tests\23_tv1_audit_hardening_test.sql'
)

foreach ($test in $databaseTests) {
    Write-Output "Running $test"
    Get-Content $test |
        docker compose exec -T db psql -v ON_ERROR_STOP=1 -U biochar -d edge_aiot_biochar
    if ($LASTEXITCODE -ne 0) {
        throw "Database test failed: $test"
    }
}
```

Validate the Compose configuration, including the optional simulator:

```powershell
docker compose --profile simulator config
```

## Machine-learning assets

The `ml/` directory preserves notebooks, demo datasets, evaluation outputs, model artifacts,
and a Python edge runtime. The notebooks use simulated data; their results should not be
presented as field validation. The Java API manages model versions, acceptance metrics,
inference records, and OTA control-plane workflows.

See the [TV6 implementation guide](docs/tv6/README.md) for model acceptance requirements and
OTA setup. Do not run legacy registration SQL in `ml/output/` against the current database.

## Repository layout

```text
backend/             Java/Spring Boot API and static web application
database/init/       PostgreSQL schema initialization
database/seed/       Development seed data
database/migrations/ Versioned SQL migrations
docs/                Feature and team implementation guides
gateway-simulator/   Optional Node.js gateway and OTA simulator
ml/                  ML notebooks, sample data, model artifacts, and edge runtime
docker-compose.yml   Local development services
.env.example         Development configuration template
```

## Feature guides

- [TV2 - IoT devices and sensors](docs/tv2/README.md)
- [TV3 - Farm, experiments, biochar, and laboratory](docs/tv3/README.md)
- [TV4 - Data quality and datasets](docs/tv4/README.md)
- [TV5 - Soil health, alerts, and reporting](docs/tv5/README.md)
- [TV6 - Embedded ML and OTA](docs/tv6/README.md)

