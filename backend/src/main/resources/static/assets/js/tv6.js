const state = {
  selectedModelId: '',
  selectedDeploymentId: '',
};

export const tv6Pages = [
  { id: 'tv6-ml', title: 'Mô hình & suy luận', permission: 'ml.read', group: 'Edge AI', icon: '⌁' },
  { id: 'tv6-ota', title: 'Triển khai OTA', permission: 'ota.read', group: 'Edge AI', icon: '⇧' },
];

const html = (value) => String(value ?? '').replace(/[&<>"']/g, (character) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
})[character]);
const numberText = (value, digits = 2) => value == null
  ? '—'
  : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: digits });
const dateText = (value) => value
  ? new Date(value).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })
  : '—';

function badge(value) {
  const code = String(value ?? '').toUpperCase();
  const kind = ['ACTIVE', 'APPROVED', 'DEPLOYED', 'RELEASED', 'PASSED'].includes(code)
    ? 'badge-ok'
    : ['FAILED', 'REJECTED', 'REVOKED', 'ROLLBACK'].includes(code)
      ? 'badge-bad'
      : ['PENDING', 'DRAFT', 'TRAINED', 'DOWNLOADING', 'VERIFY'].includes(code)
        ? 'badge-warn' : 'badge-info';
  return `<span class="badge ${kind}">${html(value || '—')}</span>`;
}

function table(headers, rows, empty) {
  return `<div class="table-wrap"><table class="table"><thead><tr>${headers.map((header) => `<th>${header}</th>`).join('')}</tr></thead>
    <tbody>${rows || `<tr><td class="empty muted" colspan="${headers.length}">${html(empty)}</td></tr>`}</tbody></table></div>`;
}

function stat(label, value, note = '') {
  return `<article class="stat"><div class="stat-label">${html(label)}</div><div class="stat-value">${html(value)}</div>
    ${note ? `<div class="small muted">${html(note)}</div>` : ''}</article>`;
}

function hasPermission(user, permission) {
  return Array.isArray(user?.permissions) && user.permissions.includes(permission);
}

export async function renderTv6Page(pageId, api, user) {
  if (pageId === 'tv6-ml') return renderMl(api, user);
  if (pageId === 'tv6-ota') return renderOta(api, user);
  return '<div class="card">Không tìm thấy trang TV6.</div>';
}

async function renderMl(api, user) {
  const [modelResponse, inferenceResponse] = await Promise.all([
    api('/ml/models'),
    api('/ml/inference-results?limit=50'),
  ]);
  const models = Array.isArray(modelResponse.data) ? modelResponse.data : [];
  const inferenceRows = Array.isArray(inferenceResponse.data) ? inferenceResponse.data : [];
  const selectedModel = models.find((model) => model.model_id === state.selectedModelId) || models[0];
  if (selectedModel) state.selectedModelId = selectedModel.model_id;
  const detailResponse = selectedModel
    ? await api(`/ml/models/${encodeURIComponent(selectedModel.model_id)}`)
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

function percent(value) {
  return value == null ? '—' : `${numberText(Number(value) * 100)}%`;
}

async function renderOta(api, user) {
  const [packageResponse, deploymentResponse, kpiResponse] = await Promise.all([
    api('/ota/packages'),
    api('/ota/deployments'),
    api('/ota/kpis'),
  ]);
  const packages = Array.isArray(packageResponse.data) ? packageResponse.data : [];
  const deployments = Array.isArray(deploymentResponse.data) ? deploymentResponse.data : [];
  const kpis = Array.isArray(kpiResponse.data) ? kpiResponse.data : [];
  const selectedDeployment = deployments.find((item) => item.deployment_id === state.selectedDeploymentId)
    || deployments[0];
  if (selectedDeployment) state.selectedDeploymentId = selectedDeployment.deployment_id;
  let detail = null;
  if (selectedDeployment) {
    const response = await api(`/ota/deployments/${encodeURIComponent(selectedDeployment.deployment_id)}`);
    detail = response.data;
  }
  const packageRows = packages.map((item) => `<tr>
    <td>${html(item.package_code)}</td><td>${html(item.package_type)}</td>
    <td>${html(item.version)}${item.model_code ? ` · ${html(item.model_code)}` : ''}</td>
    <td>${html(item.compatible_hardware?.join(', ') || '—')}</td><td>${numberText(item.size_bytes, 0)} B</td>
    <td>${badge(item.status)}</td><td class="tv6-uri">${html(item.artifact_uri)}</td>
    <td>${item.status === 'DRAFT' && hasPermission(user, 'ota.write')
      ? `<button class="btn btn-sm btn-primary" data-action="tv6-package-release" data-id="${html(item.package_id)}">Phát hành</button>`
      : item.status === 'RELEASED' && hasPermission(user, 'ota.write')
        ? `<button class="btn btn-sm" data-action="tv6-package-revoke" data-id="${html(item.package_id)}">Thu hồi</button>` : ''}</td>
    </tr>`).join('');
  const deployRows = deployments.map((item) => `<tr>
    <td><button class="btn btn-sm" data-action="tv6-select-deployment" data-id="${html(item.deployment_id)}">${html(item.package_code)}</button></td>
    <td>${html(item.gateway_code)}${item.node_code ? ` · ${html(item.node_code)}` : ''}</td>
    <td>${badge(item.status)}</td><td><progress max="100" value="${Number(item.progress_pct || 0)}"></progress> ${numberText(item.progress_pct)}%</td>
    <td>${item.integrity_ok == null ? '—' : item.integrity_ok ? badge('OK') : badge('FAILED')}</td>
    <td>${dateText(item.created_at)}</td></tr>`).join('');
  const events = Array.isArray(detail?.events) ? detail.events : [];
  const eventRows = events.map((event) => `<tr><td>${dateText(event.occurred_at)}</td>
    <td>${html(event.from_status || '—')} → ${html(event.to_status)}</td>
    <td>${numberText(event.progress_pct)}%</td><td>${html(event.message || '—')}</td></tr>`).join('');
  const released = packages.filter((item) => item.status === 'RELEASED');
  const writable = hasPermission(user, 'ota.write');
  const deployable = hasPermission(user, 'ota.deploy');

  return `<div class="tv6-page">
    <div class="page-header"><div><h1>Quản lý triển khai OTA</h1>
      <p class="muted">Kiểm tra gói, tương thích phần cứng, tiến độ tải/xác minh/kích hoạt và rollback.</p></div>
      <button class="btn" data-action="refresh-page">Làm mới</button></div>
    <div class="tv6-stats">
      ${stat('Gói đã phát hành', numberText(packages.filter((item) => item.status === 'RELEASED').length, 0))}
      ${stat('Đang chờ / tải', numberText(deployments.filter((item) => ['PENDING', 'DOWNLOADING', 'VERIFY'].includes(item.status)).length, 0))}
      ${stat('Đã kích hoạt', numberText(deployments.filter((item) => item.status === 'ACTIVE').length, 0))}
      ${stat('Thất bại / rollback', numberText(deployments.filter((item) => ['FAILED', 'ROLLBACK'].includes(item.status)).length, 0), 'Mục tiêu: thành công ≥95%, ≤10 phút')}
    </div>
    ${table(['Loại gói', 'Tỷ lệ thành công', 'Thời gian TB', 'Lâu nhất', 'Lượt >10 phút'],
    kpis.map((item) => `<tr><td>${html(item.package_type)}</td><td>${numberText(item.success_rate_pct)}%</td>
      <td>${numberText(item.avg_duration_min)} phút</td><td>${numberText(item.max_duration_min)} phút</td>
      <td>${numberText(item.over_10_min, 0)}</td></tr>`).join(''), 'Chưa có đợt OTA hoàn tất để tính KPI.')}
    <section class="card"><h2>Gói OTA</h2>
      ${table(['Mã gói', 'Loại', 'Phiên bản', 'Hardware', 'Kích thước', 'Trạng thái', 'Artifact', ''], packageRows, 'Chưa có gói OTA.')}
    </section>
    ${writable ? `<section class="card"><h2>Đăng ký gói OTA</h2>
      <form id="tv6-package-create" class="tv6-form">
        <label>Mã gói<input name="package_code" maxlength="64" required></label>
        <label>Loại<select name="package_type"><option>MODEL</option><option>FIRMWARE</option><option>CONFIG</option></select></label>
        <label>Model version ID (MODEL)<input name="model_version_id"></label>
        <label>Version<input name="version" maxlength="32" required></label>
        <label>Artifact URI<input name="artifact_uri" placeholder="https://... hoặc s3://..." required></label>
        <label>SHA-256<input name="sha256" minlength="64" maxlength="64" pattern="[A-Fa-f0-9]{64}" required></label>
        <label>Kích thước (bytes)<input name="size_bytes" type="number" min="1" step="1" required></label>
        <label>Hardware tương thích<input name="compatible_hardware" placeholder="Raspberry Pi 5" required></label>
        <label>Firmware tối thiểu<input name="min_firmware_version" placeholder="1.0.0"></label>
        <label class="tv6-wide">Ghi chú phát hành<textarea name="release_notes" rows="2"></textarea></label>
        <button class="btn btn-primary">Tạo gói nháp</button>
      </form>
    </section>` : ''}
    ${deployable ? `<section class="card"><h2>Tạo đợt triển khai</h2>
      ${released.length ? `<form id="tv6-deployment-create" class="tv6-form">
        <label>Gói<select name="package_id" required>${released.map((item) => `<option value="${html(item.package_id)}">${html(item.package_code)} · ${html(item.package_type)}</option>`).join('')}</select></label>
        <label>Gateway code<input name="gateway_code" maxlength="32" placeholder="GW01" required></label>
        <label>Node ID (để trống nếu cập nhật gateway)<input name="node_id" placeholder="UUID tùy chọn"></label>
        <button class="btn btn-primary">Tạo đợt PENDING</button>
      </form>` : '<p class="muted">Cần có gói RELEASED trước khi tạo đợt triển khai.</p>'}
    </section>` : ''}
    <section class="card"><h2>Đợt triển khai</h2>
      <p class="small muted">Gateway agent dùng scope <code>ota.update</code> để tải gói, xác minh SHA-256 và gửi trạng thái.</p>
      ${table(['Gói', 'Thiết bị', 'Trạng thái', 'Tiến độ', 'Checksum', 'Tạo lúc'], deployRows, 'Chưa có đợt triển khai.')}
    </section>
    ${detail ? `<section class="card"><div class="tv6-detail-header"><div><h2>${html(detail.package_code)} · ${html(detail.gateway_code)}</h2>
      <p class="muted">${html(detail.package_type)} ${html(detail.package_version)} · ${badge(detail.status)} · SHA-256 ${html(detail.sha256)}</p></div>
      ${deployable && detail.previous_package_id
        && (['ACTIVE', 'FAILED'].includes(detail.status)
          || (detail.status === 'ROLLBACK' && detail.rollback_success === false))
        ? `<button class="btn btn-danger" data-action="tv6-rollback" data-id="${html(detail.deployment_id)}">${detail.status === 'ROLLBACK' ? 'Thử lại rollback' : 'Rollback'}</button>` : ''}</div>
      <p class="small muted">${html(detail.error_message || detail.artifact_uri || '')}</p>
      ${detail.status === 'ROLLBACK' ? `<p>Gateway xác nhận: ${detail.rollback_success === true
        ? badge('ACTIVE') : detail.rollback_success === false ? badge('FAILED') : badge('PENDING')}</p>` : ''}
      <h3>Lịch sử trạng thái</h3>${table(['Thời điểm', 'Chuyển trạng thái', 'Tiến độ', 'Thông tin'], eventRows, 'Chưa có sự kiện.')}</section>` : ''}
  </div>`;
}

export async function handleTv6Action(button, api, navigate, notice) {
  const action = button.dataset.action;
  if (action === 'tv6-select-model') {
    state.selectedModelId = button.dataset.id;
    await navigate();
  } else if (action === 'tv6-select-deployment') {
    state.selectedDeploymentId = button.dataset.id;
    await navigate();
  } else if (action === 'tv6-approve-model') {
    await api(`/ml/versions/${encodeURIComponent(button.dataset.id)}/approve`, { method: 'POST' });
    await navigate();
    notice('Đã gửi yêu cầu duyệt model.', 'success');
  } else if (action === 'tv6-package-release' || action === 'tv6-package-revoke') {
    const operation = action.endsWith('release') ? 'release' : 'revoke';
    await api(`/ota/packages/${encodeURIComponent(button.dataset.id)}/${operation}`, { method: 'POST' });
    await navigate();
    notice(operation === 'release' ? 'Đã phát hành gói OTA.' : 'Đã thu hồi gói OTA.', 'success');
  } else if (action === 'tv6-rollback') {
    const reason = window.prompt('Lý do rollback:');
    if (reason?.trim()) {
      await api(`/ota/deployments/${encodeURIComponent(button.dataset.id)}/rollback`, {
        method: 'POST', body: { reason: reason.trim() },
      });
      await navigate();
      notice('Đã ghi nhận rollback.', 'success');
    }
  }
}

export async function handleTv6Submit(form, api, navigate, notice) {
  const values = Object.fromEntries(new FormData(form).entries());
  if (form.id === 'tv6-model-create') {
    await api('/ml/models', { method: 'POST', body: values });
    form.reset();
    await navigate();
    notice('Đã đăng ký mô hình.', 'success');
  } else if (form.id === 'tv6-version-create') {
    const { model_id: modelId, ...body } = values;
    body.size_kb = body.size_kb === '' ? null : Number(body.size_kb);
    body.quantization = body.quantization || null;
    body.dataset_version_id = body.dataset_version_id || null;
    await api(`/ml/models/${encodeURIComponent(modelId)}/versions`, { method: 'POST', body });
    form.reset();
    await navigate();
    notice('Đã tạo phiên bản model.', 'success');
  } else if (form.id === 'tv6-metrics') {
    const metrics = ['accuracy', 'precision', 'recall', 'f1', 'latency_ms_p95']
      .filter((name) => values[name] !== '')
      .map((name) => ({
        split: values.split,
        environment: values.environment,
        metric_name: name.toUpperCase(),
        metric_value: Number(values[name]),
      }));
    if (!metrics.length) throw new Error('Nhập ít nhất một metric.');
    await api(`/ml/versions/${encodeURIComponent(values.model_version_id)}/metrics`, {
      method: 'POST', body: { metrics },
    });
    await navigate();
    notice('Đã lưu metrics.', 'success');
  } else if (form.id === 'tv6-package-create') {
    const body = {
      package_code: values.package_code,
      package_type: values.package_type,
      model_version_id: values.model_version_id || null,
      version: values.version,
      artifact_uri: values.artifact_uri,
      sha256: values.sha256,
      size_bytes: Number(values.size_bytes),
      compatible_hardware: values.compatible_hardware.split(',').map((item) => item.trim()).filter(Boolean),
      min_firmware_version: values.min_firmware_version || null,
      release_notes: values.release_notes || null,
    };
    await api('/ota/packages', { method: 'POST', body });
    form.reset();
    await navigate();
    notice('Đã tạo gói OTA ở trạng thái DRAFT.', 'success');
  } else if (form.id === 'tv6-deployment-create') {
    await api('/ota/deployments', {
      method: 'POST',
      body: {
        package_id: values.package_id,
        gateway_code: values.gateway_code.trim(),
        node_id: values.node_id.trim() || null,
      },
    });
    form.reset();
    await navigate();
    notice('Đã tạo đợt triển khai PENDING.', 'success');
  }
}
