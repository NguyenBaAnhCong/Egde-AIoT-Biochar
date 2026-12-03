// Màn hình 10 — Model registry & suy luận Edge.
import { createMlApi } from '../api/ml-api.js';
import { badge, stat, table } from '../components/ui.js';
import { dateText, hasPermission, html, listOf, numberText, percent } from '../core/format.js';
import { state } from '../core/state.js';

export async function renderMlPage(http, user) {
  const api = createMlApi(http);
  const [modelResponse, inferenceResponse] = await Promise.all([
    api.getModels(),
    api.getInferenceResults(50),
  ]);
  const models = listOf(modelResponse);
  const inferenceRows = listOf(inferenceResponse);
  const selectedModel = models.find((model) => model.model_id === state.selectedModelId) || models[0];
  if (selectedModel) state.selectedModelId = selectedModel.model_id;
  const detailResponse = selectedModel
    ? await api.getModel(selectedModel.model_id)
    : { data: null };
  const model = detailResponse.data;
  const versions = Array.isArray(model?.versions) ? model.versions : [];
  const passedCount = versions.filter((version) => version.passed === true).length;
  const latencyValues = inferenceRows.map((row) => Number(row.latency_ms)).filter(Number.isFinite);
  const meanLatency = latencyValues.length
    ? latencyValues.reduce((total, value) => total + value, 0) / latencyValues.length
    : null;
  const modelRows = models.map((item) => `<tr>
    <td><button class="btn btn-sm" data-action="tv6-select-model" data-id="${html(item.model_id)}">${html(item.model_code)}</button></td>
    <td>${html(item.name)}</td><td>${html(item.task_type)}</td><td>${html(item.target)}</td>
    <td>${numberText(item.version_count, 0)}</td></tr>`).join('');
  const versionRows = versions.map((version) => `<tr>
    <td>${html(version.version)}</td><td>${html(version.framework)} ${version.quantization ? `· ${html(version.quantization)}` : ''}</td>
    <td>${badge(version.status)}</td><td>${percent(version.accuracy)}</td><td>${percent(version.precision)}</td>
    <td>${percent(version.recall)}</td><td>${percent(version.f1)}</td><td>${numberText(version.latency_ms_p95)} ms</td>
    <td>${version.passed === true ? badge('PASSED') : version.passed === false ? badge('NOT PASSED') : '—'}</td>
    <td>${hasPermission(user, 'ml.approve') && ['TRAINED', 'VALIDATING'].includes(version.status)
      ? `<button class="btn btn-sm btn-primary" data-action="tv6-approve-model" data-id="${html(version.model_version_id)}">Duyệt</button>` : ''}</td>
    </tr>`).join('');
  const inferenceTableRows = inferenceRows.map((row) => `<tr>
    <td>${dateText(row.inferred_at)}</td><td>${html(row.model_code)} · ${html(row.model_version)}</td>
    <td>${html(row.gateway_code)}</td><td>${html(row.predicted_label || JSON.stringify(row.prediction || {}))}</td>
    <td>${numberText(row.confidence, 4)}</td><td>${row.is_anomaly == null ? '—' : row.is_anomaly ? badge('ANOMALY') : badge('NORMAL')}</td>
    <td>${numberText(row.latency_ms)} ms</td></tr>`).join('');
  const writable = hasPermission(user, 'ml.write');
  const modelOptions = models.map((item) => `<option value="${html(item.model_id)}">${html(item.model_code)} · ${html(item.name)}</option>`).join('');
  const versionOptions = models.flatMap((item) => (item.model_id === model?.model_id ? versions : [])
    .map((version) => `<option value="${html(version.model_version_id)}">${html(item.model_code)} · ${html(version.version)}</option>`)).join('');

  return `<div class="tv6-page">
    <div class="page-header"><div><h1>Model registry & suy luận Edge</h1>
      <p class="muted">Theo dõi phiên bản, metric nghiệm thu, duyệt model và lịch sử inference từ gateway.</p></div>
      <button class="btn" data-action="refresh-page">Làm mới</button></div>
    <div class="tv6-stats">
      ${stat('Mô hình', numberText(models.length, 0))}
      ${stat('Phiên bản đạt nghiệm thu', numberText(passedCount, 0), 'Accuracy ≥ 0,90 · Precision ≥ 0,90 · Recall ≥ 0,80 · F1 ≥ 0,85')}
      ${stat('Inference gần đây', numberText(inferenceRows.length, 0))}
      ${stat('Latency trung bình', meanLatency == null ? '—' : `${numberText(meanLatency)} ms`, 'Ngưỡng p95 ≤ 2.000 ms')}
    </div>
    <section class="card"><h2>Danh mục mô hình</h2>
      ${table(['Mã', 'Tên', 'Tác vụ', 'Mục tiêu', 'Phiên bản'], modelRows, 'Chưa có model.')}
      ${model ? `<p class="small muted">Đang xem: ${html(model.model_code)} · ${html(model.description || 'Chưa có mô tả')}</p>` : ''}
    </section>
    <section class="card"><h2>Phiên bản & tiêu chí nghiệm thu</h2>
      ${table(['Version', 'Runtime', 'Trạng thái', 'Accuracy', 'Precision', 'Recall', 'F1', 'Latency p95', 'Kết quả', ''], versionRows, 'Mô hình này chưa có phiên bản.')}
    </section>
    ${writable ? `<div class="tv6-grid">
      <section class="card"><h2>Đăng ký mô hình</h2>
        <form id="tv6-model-create" class="tv6-form">
          <label>Mã model<input name="model_code" maxlength="32" required></label>
          <label>Tên model<input name="name" maxlength="255" required></label>
          <label>Loại tác vụ<select name="task_type" required>
            <option value="CLASSIFICATION">CLASSIFICATION</option><option value="ANOMALY_DETECTION">ANOMALY_DETECTION</option>
            <option value="FORECASTING">FORECASTING</option><option value="REGRESSION">REGRESSION</option></select></label>
          <label>Mục tiêu<input name="target" maxlength="64" required></label>
          <label>Thuật toán<input name="algorithm" maxlength="64" placeholder="RandomForest, CNN..."></label>
          <label class="tv6-wide">Mô tả<textarea name="description" rows="2"></textarea></label>
          <button class="btn btn-primary">Tạo model</button>
        </form>
      </section>
      <section class="card"><h2>Thêm phiên bản</h2>
        ${selectedModel ? `<form id="tv6-version-create" class="tv6-form">
          <input type="hidden" name="model_id" value="${html(selectedModel.model_id)}">
          <label>Version<input name="version" maxlength="32" placeholder="1.1.0" required></label>
          <label>Framework<select name="framework"><option>TFLITE</option><option>TFLM</option><option>ONNX</option><option>SKLEARN</option><option>EDGE_IMPULSE</option><option>OTHER</option></select></label>
          <label>Quantization<select name="quantization"><option value="">—</option><option>INT8</option><option>FP16</option><option>FP32</option></select></label>
          <label>Artifact URI<input name="artifact_uri" placeholder="s3://models/..." required></label>
          <label>SHA-256<input name="artifact_sha256" minlength="64" maxlength="64" pattern="[A-Fa-f0-9]{64}" required></label>
          <label>Kích thước (KB)<input name="size_kb" type="number" min="0.01" step="0.01"></label>
          <label>Hardware mục tiêu<input name="target_hardware" maxlength="64"></label>
          <label>Firmware tối thiểu<input name="min_firmware_version" maxlength="32" placeholder="1.0.0"></label>
          <button class="btn btn-primary">Tạo phiên bản</button>
        </form>` : '<p class="muted">Tạo model trước khi thêm phiên bản.</p>'}
      </section>
      <section class="card"><h2>Cập nhật metric kiểm thử</h2>
        ${versionOptions ? `<form id="tv6-metrics" class="tv6-form">
          <label>Phiên bản<select name="model_version_id" required>${versionOptions}</select></label>
          <label>Split<select name="split"><option>TEST</option><option>VAL</option><option>TRAIN</option><option>FIELD</option></select></label>
          <label>Môi trường<select name="environment"><option>OFFLINE</option><option>EDGE</option></select></label>
          <label>Accuracy (0–1)<input name="accuracy" type="number" min="0" max="1" step="0.0001"></label>
          <label>Precision (0–1)<input name="precision" type="number" min="0" max="1" step="0.0001"></label>
          <label>Recall (0–1)<input name="recall" type="number" min="0" max="1" step="0.0001"></label>
          <label>F1 (0–1)<input name="f1" type="number" min="0" max="1" step="0.0001"></label>
          <label>Latency p95 (ms)<input name="latency_ms_p95" type="number" min="0" step="0.01"></label>
          <button class="btn btn-primary">Lưu metrics</button>
        </form>` : '<p class="muted">Chưa có phiên bản để ghi metric.</p>'}
      </section>
    </div>` : ''}
    <section class="card"><h2>Lịch sử inference gần đây</h2>
      ${table(['Thời điểm', 'Mô hình', 'Gateway', 'Dự đoán', 'Confidence', 'Phát hiện', 'Latency'], inferenceTableRows, 'Chưa có kết quả inference.')}
    </section>
  </div>`;
}

export async function handleMlAction(button, http, navigate, notice) {
  const action = button.dataset.action;
  if (action === 'tv6-select-model') {
    state.selectedModelId = button.dataset.id;
    await navigate();
    return true;
  }
  if (action === 'tv6-approve-model') {
    await createMlApi(http).approveVersion(button.dataset.id);
    await navigate();
    notice('Đã gửi yêu cầu duyệt model.', 'success');
    return true;
  }
  return false;
}

export async function handleMlSubmit(form, http, navigate, notice) {
  const api = createMlApi(http);
  const values = Object.fromEntries(new FormData(form).entries());
  if (form.id === 'tv6-model-create') {
    await api.createModel(values);
    form.reset();
    await navigate();
    notice('Đã đăng ký mô hình.', 'success');
    return true;
  }
  if (form.id === 'tv6-version-create') {
    const { model_id: modelId, ...body } = values;
    body.size_kb = body.size_kb === '' ? null : Number(body.size_kb);
    body.quantization = body.quantization || null;
    body.dataset_version_id = body.dataset_version_id || null;
    await api.createVersion(modelId, body);
    form.reset();
    await navigate();
    notice('Đã tạo phiên bản model.', 'success');
    return true;
  }
  if (form.id === 'tv6-metrics') {
    const metrics = ['accuracy', 'precision', 'recall', 'f1', 'latency_ms_p95']
      .filter((name) => values[name] !== '')
      .map((name) => ({
        split: values.split,
        environment: values.environment,
        metric_name: name.toUpperCase(),
        metric_value: Number(values[name]),
      }));
    if (!metrics.length) throw new Error('Nhập ít nhất một metric.');
    await api.saveMetrics(values.model_version_id, metrics);
    await navigate();
    notice('Đã lưu metrics.', 'success');
    return true;
  }
  return false;
}
