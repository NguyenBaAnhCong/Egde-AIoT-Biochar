# TV6 — Embedded ML assets

The contents of this folder preserve the TV6 work from `aiot-main`: two training /
TFLite-conversion notebooks, the demo CSV exports, evaluation JSON, TFLite and scikit-learn
artifacts, and the Python edge runtime. The notebooks and CSVs are reference assets; the
demo data is simulated and should not be presented as field validation.

## Files

- `01_train_models.ipynb`: trains and evaluates the soil-health and sensor-anomaly models.
- `02_convert_tflite.ipynb`: converts and compares TFLite artifacts and measures inference.
- `models/`: `.tflite`, `.joblib` and model metadata JSON files.
- `edge/edge_runtime.py`: sequential inference runtime used by gateway-side Python code.
- `data/`: CSV snapshots used by the notebooks and edge-runtime example.
- `output/`: stored metrics and legacy SQL registration scripts (do not run those scripts
  against the current database; see [TV6 implementation notes](../docs/tv6/README.md)).

Run the notebooks in a Python environment with the libraries listed in their first cells.
The web backend and UI do not use Python: registry, metrics, inference-result and OTA
control-plane APIs are Java/Spring Boot; the browser UI is vanilla JavaScript.

## Current Java API

The model registry and inference APIs are under `/api/v1/ml`; OTA package and deployment
APIs are under `/api/v1/ota`. Endpoints, scopes, acceptance thresholds, request shapes and
gateway-agent setup are documented in [docs/tv6/README.md](../docs/tv6/README.md).

Model acceptance thresholds are Accuracy ≥ 0.90, Precision ≥ 0.90, Recall ≥ 0.80, F1 ≥ 0.85,
and edge p95 latency ≤ 2,000 ms. Metrics must be recorded in the existing `ml.model_metrics`
table before approval.

## Using the gateway runtime

The edge runtime depends on Python and a TFLite-compatible runtime. For example, on a
supported Raspberry Pi environment:

```powershell
python -m pip install numpy ai-edge-litert
python ml/edge/edge_runtime.py ml/models ml/data/readings.csv --limit 5
```

The anomaly detector keeps a rolling history, so call inference sequentially for each
sensor in timestamp order. Do not copy model registration SQL from the old project into
the current database; register versions and metrics through the Java API.
