const qualityState = {
  from: '',
  to: '',
  type: '',
  status: 'OPEN',
  issuePage: 1,
  auditPage: 1,
};

const datasetState = {
  datasetId: null,
  versionId: null,
  recordPage: 1,
  split: '',
  valid: '',
  labeled: '',
};

const supportedRuleTypes = ['RANGE', 'RATE_OF_CHANGE'];
const issueTypes = [
  'OUT_OF_RANGE', 'SPIKE', 'FLATLINE', 'MISSING', 'DUPLICATE',
  'INVALID_TIMESTAMP', 'SENSOR_FAULT', 'LAB_MISMATCH', 'OTHER',
];

export const tv4Pages = [
  { id: 'tv4-quality', title: 'Chất lượng dữ liệu', permission: 'data_quality.read', group: 'Dữ liệu', icon: '✓' },
  { id: 'tv4-datasets', title: 'Dataset & nhãn', permission: 'dataset.read', group: 'Dữ liệu', icon: '▤' },
];

const html = (value) => String(value ?? '').replace(/[&<>"']/g, (character) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
})[character]);

const numberText = (value, digits = 2) => value == null
  ? '—'
  : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: digits });

const dateText = (value) => value ? new Date(value).toLocaleString('vi-VN') : '—';

function dayStart(value) {
  return value ? new Date(`${value}T00:00:00.000Z`).toISOString() : '';
}

function dayAfter(value) {
  if (!value) return '';
  const date = new Date(`${value}T00:00:00.000Z`);
  date.setUTCDate(date.getUTCDate() + 1);
  return date.toISOString();
}

function dateQuery(from, to) {
  const query = new URLSearchParams();
  if (from && to) {
    query.set('from', dayStart(from));
    query.set('to', dayAfter(to));
  }
  return query;
}

function toIsoDateTime(value, field) {
  if (!value) throw new Error(`${field} là trường bắt buộc.`);
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) throw new Error(`${field} không hợp lệ.`);
  return date.toISOString();
}

function localDateTime(daysAgo = 0) {
  const date = new Date();
  date.setDate(date.getDate() - daysAgo);
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

function badge(value, kind = '') {
  const normalized = String(value ?? '').toUpperCase();
  const className = kind || (
    ['VALID', 'BUILT', 'FROZEN', 'CONFIRMED', 'CORRECTED', 'APPROVED'].includes(normalized)
      ? 'badge-ok'
      : ['INVALID', 'ERROR', 'IGNORED', 'DEPRECATED'].includes(normalized)
        ? 'badge-bad'
        : ['OPEN', 'SUSPECT', 'DRAFT', 'WARN'].includes(normalized)
          ? 'badge-warn'
          : 'badge-info'
  );
  return `<span class="badge ${className}">${html(value || '—')}</span>`;
}

function pageButtons(action, meta, page) {
  const last = Math.max(1, Math.ceil((meta?.total || 0) / (meta?.limit || 10)));
  if (last <= 1) return '';
  return `<div class="tv4-pager">
    <button class="btn btn-sm" data-action="${action}" data-page="${page - 1}" ${page <= 1 ? 'disabled' : ''}>Trước</button>
    <span class="small muted">Trang ${page}/${last} · ${numberText(meta.total, 0)} bản ghi</span>
    <button class="btn btn-sm" data-action="${action}" data-page="${page + 1}" ${page >= last ? 'disabled' : ''}>Tiếp</button>
  </div>`;
}

function selectOptions(items, valueField, labelField, selected) {
  return items.map((item) => `<option value="${html(item[valueField])}" ${String(item[valueField]) === String(selected) ? 'selected' : ''}>
    ${html(item[labelField])}</option>`).join('');
}

async function renderQuality(api, user) {
  const state = qualityState;
  const dateFilters = dateQuery(state.from, state.to);
  const issueQuery = new URLSearchParams({
    page: String(state.issuePage),
    limit: '10',
  });
  if (state.type) issueQuery.set('type', state.type);
  if (state.status) issueQuery.set('status', state.status);
  for (const [key, value] of dateFilters) issueQuery.set(key, value);

  const auditQuery = new URLSearchParams({ page: String(state.auditPage), limit: '10' });
  const statsPath = dateFilters.toString() ? `/quality/stats?${dateFilters}` : '/quality/stats';
  const [
    { data: stats },
    { data: kpis },
    { data: rules },
    { data: checks },
    { data: issues, meta: issueMeta },
    { data: audit, meta: auditMeta },
  ] = await Promise.all([
    api(statsPath),
    api('/quality/kpis'),
    api('/quality/rules'),
    api('/quality/checks'),
    api(`/quality/issues?${issueQuery}`),
    api(`/quality/audit?${auditQuery}`),
  ]);
  const summary = stats.summary || {};
  const write = user.permissions.includes('data_quality.write');
  const statCards = [
    ['Quan sát', summary.observations, ''],
    ['Hợp lệ', summary.valid, 'stat-ok'],
    ['Không hợp lệ', summary.invalid, 'stat-bad'],
    ['Trùng lặp', summary.duplicates, summary.duplicates ? 'stat-warn' : 'stat-ok'],
    ['Thiếu dữ liệu', summary.missing, summary.missing ? 'stat-warn' : 'stat-ok'],
    ['Ngoại lệ', summary.outliers, summary.outliers ? 'stat-warn' : 'stat-ok'],
  ].map(([label, value, style]) => `<article class="stat ${style}">
    <div class="stat-label">${label}</div><div class="stat-value">${numberText(value, 0)}</div>
  </article>`).join('');

  const kpiRows = kpis.map((item) => `<tr>
    <td>${html(item.name_vi)}</td><td>${numberText(item.current_value)} ${html(item.unit || '')}</td>
    <td>${numberText(item.target_value)} ${html(item.unit || '')}</td>
    <td>${item.passed == null ? badge('Chưa có dữ liệu') : badge(item.passed ? 'Đạt' : 'Chưa đạt', item.passed ? 'badge-ok' : 'badge-bad')}</td>
  </tr>`).join('');
  const dailyRows = (stats.daily || []).map((row) => `<tr>
    <td>${html(row.day)}</td><td>${numberText(row.expected, 0)}</td><td>${numberText(row.received, 0)}</td>
    <td>${numberText(row.valid, 0)}</td><td>${numberText(row.invalid, 0)}</td><td>${numberText(row.duplicates, 0)}</td>
  </tr>`).join('');
  const checkRows = checks.map((check) => `<tr>
    <td>${dateText(check.started_at)}</td><td>${html(check.target)}</td>
    <td>${dateText(check.scope_from)} – ${dateText(check.scope_to)}</td>
    <td>${numberText(check.records_checked, 0)}</td><td>${numberText(check.pass_rate_pct)}%</td>
    <td>${badge(check.status)}</td>
  </tr>`).join('');
  const ruleRows = rules.map((rule) => `<tr>
    <td><strong>${html(rule.rule_code)}</strong><div class="small muted">${html(rule.name)}</div></td>
    <td>${badge(rule.rule_type)}<div class="small muted">${html(rule.parameter_code || '—')}</div></td>
    <td>${rule.min_value == null ? '—' : numberText(rule.min_value)} – ${rule.max_value == null ? '—' : numberText(rule.max_value)}
      ${rule.max_delta == null ? '' : `<div class="small muted">Δ max ${numberText(rule.max_delta)}</div>`}</td>
    <td>${badge(rule.severity, rule.severity === 'ERROR' ? 'badge-bad' : 'badge-warn')}</td>
    <td>${badge(rule.is_active ? 'Đang bật' : 'Đã tắt', rule.is_active ? 'badge-ok' : '')}</td>
    <td>${write ? `<form class="tv4-inline-form" id="tv4-rule-update-${html(rule.rule_id)}" data-rule-id="${html(rule.rule_id)}">
      <label class="tv4-compact"><span class="sr-only">Mức độ</span><select name="severity">
        <option value="WARN" ${rule.severity === 'WARN' ? 'selected' : ''}>WARN</option>
        <option value="ERROR" ${rule.severity === 'ERROR' ? 'selected' : ''}>ERROR</option>
      </select></label>
      <label class="tv4-check"><input type="checkbox" name="is_active" ${rule.is_active ? 'checked' : ''}> Bật</label>
      <button class="btn btn-sm" type="submit">Lưu</button>
    </form>` : '—'}</td>
  </tr>`).join('');
  const issueRows = issues.map((issue) => `<tr>
    <td>${dateText(issue.observed_at)}<div class="small muted">Phát hiện ${dateText(issue.detected_at)}</div></td>
    <td>${badge(issue.issue_type)}<div class="small muted">${html(issue.parameter_code || '')}</div></td>
    <td>${html(issue.sensor_code || issue.sensor_id || '—')}<div class="small muted">${html(issue.plot_code || '')}</div></td>
    <td>${numberText(issue.observed_value)}</td><td>${badge(issue.severity, issue.severity === 'ERROR' ? 'badge-bad' : 'badge-warn')}</td>
    <td>${badge(issue.status)}</td>
    <td><div class="tv4-actions">
      ${write && issue.status === 'OPEN' ? `<button class="btn btn-sm" data-action="tv4-confirm-issue" data-id="${html(issue.issue_id)}">Xác nhận</button>
        <button class="btn btn-sm" data-action="tv4-ignore-issue" data-id="${html(issue.issue_id)}">Bỏ qua</button>` : ''}
      ${write && issue.status === 'OPEN' && issue.issue_type !== 'INVALID_TIMESTAMP'
        && issue.source_table === 'iot.sensor_readings' && issue.source_record_id != null ? `<details class="tv4-correction">
        <summary>Sửa số đo</summary>
        <form class="tv4-correction-form" id="tv4-correct-${html(issue.issue_id)}" data-issue-id="${html(issue.issue_id)}">
          <label class="field"><span class="field-label">Lý do</span><input name="reason" required maxlength="500"></label>
          <div class="tv4-value-grid">
            ${[['ph', 'pH'], ['ec', 'EC'], ['soil_moisture', 'Độ ẩm'], ['soil_temperature', 'Nhiệt độ'], ['n', 'N'], ['p', 'P'], ['k', 'K']]
              .map(([name, label]) => `<label class="field"><span class="field-label">${label}</span><input name="${name}" type="number" step="any"></label>`).join('')}
          </div>
          <button class="btn btn-sm btn-primary" type="submit">Lưu chỉnh sửa</button>
        </form></details>` : ''}
    </div></td>
  </tr>`).join('');
  const auditRows = audit.map((entry) => `<tr>
    <td>${dateText(entry.occurred_at)}</td><td>${html(entry.source_table)}</td><td>${html(entry.record_id || '—')}</td>
    <td>${badge(entry.action)}</td><td>${html(entry.reason || '—')}</td><td>${html(entry.actor_type || '—')}</td>
  </tr>`).join('');

  return `<div class="tv4-page" data-tv4-page="tv4-quality"><div id="notice" hidden></div>
    <div class="page-header"><div><h1>Chất lượng dữ liệu</h1>
      <p class="muted">Theo dõi QC cảm biến, xử lý issue và kiểm tra nhật ký dữ liệu.</p></div>
      <div class="page-actions"><button class="btn" data-action="refresh-page">Làm mới</button></div></div>
    <form class="toolbar card" id="tv4-quality-filter">
      <label class="field"><span class="field-label">Từ ngày</span><input name="from" type="date" value="${html(state.from)}"></label>
      <label class="field"><span class="field-label">Đến ngày</span><input name="to" type="date" value="${html(state.to)}"></label>
      <label class="field"><span class="field-label">Loại issue</span><select name="type">
        <option value="">Tất cả</option>${issueTypes.map((type) => `<option ${type === state.type ? 'selected' : ''}>${type}</option>`).join('')}
      </select></label>
      <label class="field"><span class="field-label">Trạng thái</span><select name="status">
        ${['OPEN', 'CONFIRMED', 'CORRECTED', 'IGNORED'].map((status) => `<option ${status === state.status ? 'selected' : ''}>${status}</option>`).join('')}
        <option value="" ${!state.status ? 'selected' : ''}>Tất cả</option>
      </select></label>
      <button class="btn btn-primary" type="submit">Lọc dữ liệu</button>
    </form>
    <div class="grid-3 tv4-stat-grid">${statCards}</div>
    ${write ? `<article class="card"><div class="card-head"><div><h2>Chạy kiểm tra QC</h2>
      <p class="small muted">Engine hiện áp dụng quy tắc RANGE, RATE_OF_CHANGE và kiểm tra timestamp.</p></div></div>
      <form class="toolbar" id="tv4-run-checks">
        <label class="field"><span class="field-label">Từ ngày</span><input name="from" type="date" value="${html(state.from)}" required></label>
        <label class="field"><span class="field-label">Đến ngày</span><input name="to" type="date" value="${html(state.to)}" required></label>
        <label class="field"><span class="field-label">Độ trễ tối đa</span><input name="max_delay" value="7 days" pattern="[0-9]+\\s*(minutes?|hours?|days?)" required></label>
        <button class="btn btn-primary" type="submit">Chạy QC</button>
      </form>
    </article>` : ''}
    <div class="grid-2">
      <article class="card"><div class="card-head"><h2>KPI nghiệm thu</h2></div>
        <div class="table-wrap"><table class="table"><thead><tr><th>Chỉ số</th><th>Hiện tại</th><th>Mục tiêu</th><th>Kết quả</th></tr></thead>
        <tbody>${kpiRows || '<tr><td class="empty" colspan="4">Chưa có KPI.</td></tr>'}</tbody></table></div></article>
      <article class="card"><div class="card-head"><h2>Thu thập theo ngày</h2></div>
        <div class="table-wrap"><table class="table"><thead><tr><th>Ngày</th><th>Dự kiến</th><th>Nhận</th><th>Hợp lệ</th><th>Lỗi</th><th>Trùng</th></tr></thead>
        <tbody>${dailyRows || '<tr><td class="empty" colspan="6">Không có số liệu trong khoảng thời gian này.</td></tr>'}</tbody></table></div></article>
    </div>
    <article class="card"><div class="card-head"><div><h2>Quy tắc QC</h2><p class="small muted">${rules.length} quy tắc · đang dùng cho sensor readings.</p></div></div>
      ${write ? `<details class="tv4-create"><summary>Thêm quy tắc</summary>
        <form class="form tv4-form-grid" id="tv4-rule-create">
          <label class="field"><span class="field-label">Mã quy tắc</span><input name="rule_code" required maxlength="32" pattern="[A-Za-z0-9_]+"></label>
          <label class="field"><span class="field-label">Tên</span><input name="name" required maxlength="255"></label>
          <label class="field"><span class="field-label">Loại</span><select name="rule_type">${supportedRuleTypes.map((type) => `<option>${type}</option>`).join('')}</select></label>
          <label class="field"><span class="field-label">Chỉ tiêu</span><input name="parameter_code" required maxlength="32" placeholder="PH, EC, MOISTURE…"></label>
          <label class="field"><span class="field-label">Giá trị nhỏ nhất</span><input name="min_value" type="number" step="any"></label>
          <label class="field"><span class="field-label">Giá trị lớn nhất</span><input name="max_value" type="number" step="any"></label>
          <label class="field"><span class="field-label">Độ biến thiên tối đa</span><input name="max_delta" type="number" step="any"></label>
          <label class="field"><span class="field-label">Mức độ</span><select name="severity"><option>ERROR</option><option>WARN</option></select></label>
          <label class="field tv4-wide"><span class="field-label">Mô tả</span><input name="description" maxlength="2000"></label>
          <div><button class="btn btn-primary" type="submit">Tạo quy tắc</button></div>
        </form></details>` : ''}
      <div class="table-wrap"><table class="table"><thead><tr><th>Quy tắc</th><th>Loại / chỉ tiêu</th><th>Ngưỡng</th><th>Mức độ</th><th>Trạng thái</th><th>Quản lý</th></tr></thead>
      <tbody>${ruleRows || '<tr><td class="empty" colspan="6">Chưa có quy tắc QC.</td></tr>'}</tbody></table></div></article>
    <article class="card"><div class="card-head"><div><h2>Issue dữ liệu</h2><p class="small muted">${numberText(issueMeta?.total, 0)} kết quả</p></div></div>
      <div class="table-wrap"><table class="table"><thead><tr><th>Thời điểm</th><th>Issue</th><th>Sensor / ô</th><th>Giá trị</th><th>Mức độ</th><th>Trạng thái</th><th>Xử lý</th></tr></thead>
      <tbody>${issueRows || '<tr><td class="empty" colspan="7">Không có issue phù hợp.</td></tr>'}</tbody></table></div>
      ${pageButtons('tv4-issues-page', issueMeta, state.issuePage)}</article>
    <article class="card"><div class="card-head"><div><h2>Lịch sử kiểm tra</h2><p class="small muted">Các lần chạy QC gần nhất.</p></div></div>
      <div class="table-wrap"><table class="table"><thead><tr><th>Bắt đầu</th><th>Phạm vi</th><th>Khoảng thời gian</th><th>Số đo</th><th>Đạt</th><th>Trạng thái</th></tr></thead>
      <tbody>${checkRows || '<tr><td class="empty" colspan="6">Chưa có lần chạy QC.</td></tr>'}</tbody></table></div></article>
    <article class="card"><div class="card-head"><div><h2>Audit dữ liệu</h2><p class="small muted">${numberText(auditMeta?.total, 0)} thay đổi</p></div></div>
      <div class="table-wrap"><table class="table"><thead><tr><th>Thời điểm</th><th>Nguồn</th><th>Mã bản ghi</th><th>Thao tác</th><th>Lý do</th><th>Tác nhân</th></tr></thead>
      <tbody>${auditRows || '<tr><td class="empty" colspan="6">Chưa có lịch sử audit.</td></tr>'}</tbody></table></div>
      ${pageButtons('tv4-audit-page', auditMeta, state.auditPage)}</article>
  </div>`;
}

async function renderDatasets(api, user) {
  const state = datasetState;
  const [{ data: datasets, meta }, { data: labels }] = await Promise.all([
    api('/datasets?page=1&limit=50'),
    api('/datasets/labels'),
  ]);
  if (!datasets.some((dataset) => dataset.dataset_id === state.datasetId)) {
    state.datasetId = datasets[0]?.dataset_id || null;
    state.versionId = null;
  }
  const write = user.permissions.includes('dataset.write');
  const datasetRows = datasets.map((dataset) => `<tr>
    <td><strong>${html(dataset.dataset_code)}</strong><div class="small muted">${html(dataset.name)}</div></td>
    <td>${badge(dataset.purpose)}</td>
    <td>${dataset.latest_version_no == null ? '—' : `v${dataset.latest_version_no}`}</td>
    <td>${dataset.latest_status ? badge(dataset.latest_status) : '—'}</td>
    <td>${numberText(dataset.valid_count, 0)} / ${numberText(dataset.record_count, 0)}</td>
    <td><button class="btn btn-sm ${dataset.dataset_id === state.datasetId ? 'btn-primary' : ''}" data-action="tv4-select-dataset" data-id="${html(dataset.dataset_id)}">Mở</button></td>
  </tr>`).join('');
  const createDataset = write ? `<details class="tv4-create"><summary>Tạo dataset</summary>
    <form class="form tv4-form-grid" id="tv4-dataset-create">
      <label class="field"><span class="field-label">Mã dataset</span><input name="dataset_code" required maxlength="32" pattern="[A-Za-z0-9][A-Za-z0-9_-]*"></label>
      <label class="field"><span class="field-label">Tên dataset</span><input name="name" required maxlength="255"></label>
      <label class="field"><span class="field-label">Mục đích</span><select name="purpose">
        <option>REFERENCE</option><option>TRAINING</option><option>EVALUATION</option><option>FIELD_TEST</option>
      </select></label>
      <label class="field"><span class="field-label">Số quan sát hợp lệ tối thiểu</span><input name="min_valid_observations" type="number" min="1" value="10000" required></label>
      <label class="field tv4-wide"><span class="field-label">Mô tả</span><input name="description" maxlength="4000"></label>
      <div><button class="btn btn-primary" type="submit">Tạo dataset</button></div>
    </form></details>` : '';

  if (!state.datasetId) {
    return `<div class="tv4-page" data-tv4-page="tv4-datasets"><div id="notice" hidden></div>
      <div class="page-header"><div><h1>Dataset & nhãn</h1><p class="muted">Quản lý phiên bản dữ liệu phục vụ phân tích và huấn luyện.</p></div></div>
      <article class="card"><div class="card-head"><h2>Dataset</h2><span class="small muted">${meta?.total ?? datasets.length} mục</span></div>
        ${createDataset}<div class="table-wrap"><table class="table"><thead><tr><th>Dataset</th><th>Mục đích</th><th>Phiên bản</th><th>Trạng thái</th><th>Hợp lệ / tổng</th><th></th></tr></thead>
        <tbody>${datasetRows || '<tr><td class="empty" colspan="6">Chưa có dataset.</td></tr>'}</tbody></table></div></article></div>`;
  }

  const { data: versions } = await api(`/datasets/${encodeURIComponent(state.datasetId)}/versions`);
  if (!versions.some((version) => version.dataset_version_id === state.versionId)) {
    state.versionId = versions[0]?.dataset_version_id || null;
  }
  const currentDataset = datasets.find((dataset) => dataset.dataset_id === state.datasetId);
  const versionsRows = versions.map((version) => `<tr>
    <td>v${numberText(version.version_no, 0)}</td><td>${dateText(version.time_from)} – ${dateText(version.time_to)}</td>
    <td>${badge(version.status)}</td><td>${numberText(version.records, 0)}</td>
    <td>${numberText(version.valid_records, 0)} / ${numberText(version.min_valid_observations, 0)}</td>
    <td>${numberText(version.labeled_records, 0)}</td>
    <td><button class="btn btn-sm ${version.dataset_version_id === state.versionId ? 'btn-primary' : ''}" data-action="tv4-select-version" data-id="${html(version.dataset_version_id)}">Mở</button></td>
  </tr>`).join('');
  let version = versions.find((item) => item.dataset_version_id === state.versionId);
  let records = [];
  let recordMeta = null;
  let distribution = [];
  if (version) {
    const recordQuery = new URLSearchParams({ page: String(state.recordPage), limit: '20' });
    if (state.split) recordQuery.set('split', state.split);
    if (state.valid) recordQuery.set('valid', state.valid);
    if (state.labeled) recordQuery.set('labeled', state.labeled);
    const [{ data: recordRows, meta: rowMeta }, { data: labelDistribution }] = await Promise.all([
      api(`/datasets/versions/${encodeURIComponent(version.dataset_version_id)}/records?${recordQuery}`),
      api(`/datasets/versions/${encodeURIComponent(version.dataset_version_id)}/distribution`),
    ]);
    records = recordRows;
    recordMeta = rowMeta;
    distribution = labelDistribution;
  }

  const versionForm = write ? `<details class="tv4-create"><summary>Tạo phiên bản</summary>
    <form class="form tv4-form-grid" id="tv4-version-create">
      <label class="field"><span class="field-label">Từ thời điểm</span><input name="time_from" type="datetime-local" value="${localDateTime(7)}" required></label>
      <label class="field"><span class="field-label">Đến thời điểm</span><input name="time_to" type="datetime-local" value="${localDateTime()}" required></label>
      <label class="field"><span class="field-label">Gộp dữ liệu</span><select name="aggregation"><option>RAW</option><option>HOURLY</option><option>DAILY</option></select></label>
      <label class="field"><span class="field-label">Chiến lược chia tập</span><select name="split_strategy"><option>BY_TIME</option><option>BY_PLOT</option><option>BY_BLOCK</option><option>RANDOM</option></select></label>
      <label class="field"><span class="field-label">TRAIN (%)</span><input name="train_pct" type="number" min="0" max="100" step="any" value="70" required></label>
      <label class="field"><span class="field-label">VAL (%)</span><input name="val_pct" type="number" min="0" max="100" step="any" value="15" required></label>
      <label class="field"><span class="field-label">TEST (%)</span><input name="test_pct" type="number" min="0" max="100" step="any" value="15" required></label>
      <label class="field"><span class="field-label">Random seed</span><input name="random_seed" type="number" value="42" required></label>
      <label class="field tv4-wide"><span class="field-label">Ghi chú</span><input name="notes" maxlength="2000"></label>
      <div><button class="btn btn-primary" type="submit">Tạo phiên bản</button></div>
    </form></details>` : '';

  const readinessPanel = version ? `<article class="card tv4-readiness">
    <div class="card-head"><div><h2>Phiên bản v${numberText(version.version_no, 0)} · ${html(version.dataset_code)}</h2>
      <p class="small muted">${dateText(version.time_from)} – ${dateText(version.time_to)} · ${html(version.aggregation)} · ${html(version.split_strategy)}</p></div>
      ${badge(version.status)}</div>
    <div class="grid-3 tv4-stat-grid">
      <article class="stat"><div class="stat-label">Bản ghi</div><div class="stat-value">${numberText(version.records, 0)}</div></article>
      <article class="stat ${version.meets_min_observations ? 'stat-ok' : 'stat-warn'}"><div class="stat-label">Hợp lệ / yêu cầu</div><div class="stat-value">${numberText(version.valid_records, 0)} <span class="stat-unit">/ ${numberText(version.min_valid_observations, 0)}</span></div></article>
      <article class="stat ${Number(version.leaking_groups) ? 'stat-bad' : 'stat-ok'}"><div class="stat-label">Nhóm bị leakage</div><div class="stat-value">${numberText(version.leaking_groups, 0)}</div></article>
    </div>
    <div class="tv4-actions tv4-version-actions">
      ${write && version.status !== 'FROZEN' ? `<button class="btn btn-primary" data-action="tv4-build" data-id="${html(version.dataset_version_id)}">Build lại phiên bản</button>
        <button class="btn" data-action="tv4-freeze" data-id="${html(version.dataset_version_id)}"
          ${version.status !== 'BUILT' || !version.meets_min_observations || Number(version.leaking_groups) > 0 ? 'disabled' : ''}>Freeze</button>` : ''}
      ${version.status === 'FROZEN' ? `<button class="btn" data-action="tv4-export" data-id="${html(version.dataset_version_id)}">Xuất CSV</button>
        <span class="small muted">Checksum: ${html(version.checksum || '—')}</span>` : ''}
    </div>
  </article>` : '<article class="card empty muted">Dataset chưa có phiên bản. Tạo một phiên bản để bắt đầu.</article>';

  const distributionRows = distribution.map((row) => `<tr>
    <td>${badge(row.label_code)} ${html(row.name_vi)}</td><td>${badge(row.split || '—')}</td>
    <td>${html(row.label_source || '—')}</td><td>${numberText(row.count, 0)}</td>
  </tr>`).join('');
  const recordRows = records.map((record) => `<tr>
    <td>${dateText(record.observed_at)}</td><td>${html(record.plot_code || record.plot_id)}</td>
    <td>${numberText(record.ph)} / ${numberText(record.ec, 3)}</td>
    <td>${numberText(record.soil_moisture)}% / ${numberText(record.soil_temperature)}°C</td>
    <td>${numberText(record.n)} / ${numberText(record.p)} / ${numberText(record.k)}</td>
    <td>${record.label_code ? `${badge(record.label_code)}<div class="small muted">${html(record.label_source || '')}</div>` : '—'}</td>
    <td>${badge(record.split || '—')} ${record.valid_flag ? badge('Hợp lệ', 'badge-ok') : badge('Không hợp lệ', 'badge-bad')}</td>
    <td>${write && version.status !== 'FROZEN' && record.valid_flag ? `<form class="tv4-label-form" id="tv4-label-${html(record.record_id)}" data-record-id="${html(record.record_id)}">
      <select name="label_id" required aria-label="Nhãn"><option value="" ${record.label_id ? '' : 'selected'}>Chọn nhãn</option>${selectOptions(labels, 'label_id', 'name_vi', record.label_id)}</select>
      <button class="btn btn-sm" type="submit">Gán</button></form>` : '—'}</td>
  </tr>`).join('');

  return `<div class="tv4-page" data-tv4-page="tv4-datasets"><div id="notice" hidden></div>
    <div class="page-header"><div><h1>Dataset & nhãn</h1><p class="muted">Tạo dữ liệu có phiên bản, kiểm tra readiness/leakage, gán nhãn và xuất CSV.</p></div>
      <div class="page-actions"><button class="btn" data-action="refresh-page">Làm mới</button></div></div>
    <article class="card"><div class="card-head"><div><h2>Dataset</h2><p class="small muted">${meta?.total ?? datasets.length} dataset</p></div></div>
      ${createDataset}<div class="table-wrap"><table class="table"><thead><tr><th>Dataset</th><th>Mục đích</th><th>Phiên bản</th><th>Trạng thái</th><th>Hợp lệ / tổng</th><th></th></tr></thead>
      <tbody>${datasetRows || '<tr><td class="empty" colspan="6">Chưa có dataset.</td></tr>'}</tbody></table></div></article>
    <article class="card"><div class="card-head"><div><h2>Phiên bản: ${html(currentDataset?.dataset_code || '')}</h2><p class="small muted">Tạo phiên bản mới bằng khoảng thời gian, độ phân giải và chiến lược chia tập.</p></div></div>
      ${versionForm}<div class="table-wrap"><table class="table"><thead><tr><th>Phiên bản</th><th>Khoảng thời gian</th><th>Trạng thái</th><th>Bản ghi</th><th>Hợp lệ / yêu cầu</th><th>Đã gán nhãn</th><th></th></tr></thead>
      <tbody>${versionsRows || '<tr><td class="empty" colspan="7">Chưa có phiên bản.</td></tr>'}</tbody></table></div></article>
    ${readinessPanel}
    ${version ? `<div class="grid-2"><article class="card"><div class="card-head"><h2>Phân bố nhãn</h2></div>
      <div class="table-wrap"><table class="table"><thead><tr><th>Nhãn</th><th>Tập</th><th>Nguồn</th><th>Số bản ghi</th></tr></thead>
      <tbody>${distributionRows || '<tr><td class="empty" colspan="4">Chưa có nhãn.</td></tr>'}</tbody></table></div></article>
      <article class="card"><div class="card-head"><h2>Nhãn sức khỏe đất</h2></div>
        <div class="tv4-label-list">${labels.map((label) => `<div>${badge(label.label_code)}<span>${html(label.name_vi)}</span></div>`).join('') || '<span class="muted">Chưa cấu hình nhãn.</span>'}</div>
      </article></div>
      <article class="card"><div class="card-head"><div><h2>Bản ghi dataset</h2><p class="small muted">${numberText(recordMeta?.total, 0)} bản ghi</p></div></div>
        <form class="toolbar" id="tv4-record-filter">
          <label class="field"><span class="field-label">Tập</span><select name="split">
            <option value="">Tất cả</option>${['TRAIN', 'VAL', 'TEST'].map((split) => `<option ${split === state.split ? 'selected' : ''}>${split}</option>`).join('')}
          </select></label>
          <label class="field"><span class="field-label">Hợp lệ</span><select name="valid">
            <option value="">Tất cả</option><option value="true" ${state.valid === 'true' ? 'selected' : ''}>Có</option><option value="false" ${state.valid === 'false' ? 'selected' : ''}>Không</option>
          </select></label>
          <label class="field"><span class="field-label">Nhãn</span><select name="labeled">
            <option value="">Tất cả</option><option value="true" ${state.labeled === 'true' ? 'selected' : ''}>Đã gán</option><option value="false" ${state.labeled === 'false' ? 'selected' : ''}>Chưa gán</option>
          </select></label><button class="btn btn-primary" type="submit">Lọc</button>
        </form>
        <div class="table-wrap"><table class="table"><thead><tr><th>Thời điểm</th><th>Ô thí nghiệm</th><th>pH / EC</th><th>Độ ẩm / nhiệt độ</th><th>N / P / K</th><th>Nhãn</th><th>Chia tập / QC</th><th>Gán nhãn</th></tr></thead>
        <tbody>${recordRows || '<tr><td class="empty" colspan="8">Không có bản ghi phù hợp.</td></tr>'}</tbody></table></div>
        ${pageButtons('tv4-record-page', recordMeta, state.recordPage)}</article>` : ''}
  </div>`;
}

export async function renderTv4Page(pageId, api, user) {
  if (pageId === 'tv4-quality') return renderQuality(api, user);
  if (pageId === 'tv4-datasets') return renderDatasets(api, user);
  return '<div class="card">Không tìm thấy trang TV4.</div>';
}

function numericValue(value) {
  if (value == null || value === '') return null;
  const number = Number(value);
  if (!Number.isFinite(number)) throw new Error('Giá trị số không hợp lệ.');
  return number;
}

function formEntries(form) {
  return Object.fromEntries(new FormData(form).entries());
}

export async function handleTv4Submit(form, api, navigate, notify, pageId) {
  try {
    const input = formEntries(form);
    if (form.id === 'tv4-quality-filter') {
      if ((input.from && !input.to) || (!input.from && input.to)) {
        throw new Error('Hãy chọn cả ngày bắt đầu và ngày kết thúc.');
      }
      qualityState.from = input.from || '';
      qualityState.to = input.to || '';
      qualityState.type = input.type || '';
      qualityState.status = input.status || '';
      qualityState.issuePage = 1;
      qualityState.auditPage = 1;
      await navigate();
      return true;
    }
    if (form.id === 'tv4-run-checks') {
      if (input.from > input.to) throw new Error('Ngày kết thúc phải sau hoặc bằng ngày bắt đầu.');
      await api('/quality/checks', {
        method: 'POST',
        body: { from: dayStart(input.from), to: dayAfter(input.to), max_delay: input.max_delay },
      });
      await navigate();
      notify('Đã chạy kiểm tra chất lượng dữ liệu.', 'success');
      return true;
    }
    if (form.id === 'tv4-rule-create') {
      const body = {
        rule_code: input.rule_code.trim().toUpperCase(),
        name: input.name.trim(),
        target: 'SENSOR_READING',
        rule_type: input.rule_type,
        parameter_code: input.parameter_code.trim().toUpperCase(),
        min_value: numericValue(input.min_value),
        max_value: numericValue(input.max_value),
        max_delta: numericValue(input.max_delta),
        severity: input.severity,
        description: input.description.trim() || null,
      };
      await api('/quality/rules', { method: 'POST', body });
      await navigate();
      notify('Đã tạo quy tắc QC.', 'success');
      return true;
    }
    if (form.id.startsWith('tv4-rule-update-')) {
      const body = {
        severity: input.severity,
        is_active: form.elements.namedItem('is_active').checked,
      };
      await api(`/quality/rules/${encodeURIComponent(form.dataset.ruleId)}`, { method: 'PATCH', body });
      await navigate();
      notify('Đã cập nhật quy tắc QC.', 'success');
      return true;
    }
    if (form.id.startsWith('tv4-correct-')) {
      const values = {};
      for (const field of ['ph', 'ec', 'soil_moisture', 'soil_temperature', 'n', 'p', 'k']) {
        const value = numericValue(input[field]);
        if (value != null) values[field] = value;
      }
      if (!Object.keys(values).length) throw new Error('Nhập ít nhất một giá trị cần sửa.');
      await api(`/quality/issues/${encodeURIComponent(form.dataset.issueId)}/correct`, {
        method: 'POST', body: { reason: input.reason.trim(), values },
      });
      await navigate();
      notify('Đã chỉnh sửa số đo và xử lý issue.', 'success');
      return true;
    }
    if (form.id === 'tv4-dataset-create') {
      const body = {
        dataset_code: input.dataset_code.trim().toUpperCase(),
        name: input.name.trim(),
        purpose: input.purpose,
        min_valid_observations: numericValue(input.min_valid_observations),
        description: input.description.trim() || null,
      };
      const { data } = await api('/datasets', { method: 'POST', body });
      datasetState.datasetId = data.dataset_id;
      datasetState.versionId = null;
      await navigate();
      notify('Đã tạo dataset.', 'success');
      return true;
    }
    if (form.id === 'tv4-version-create') {
      const ratios = [numericValue(input.train_pct), numericValue(input.val_pct), numericValue(input.test_pct)];
      if (ratios.some((ratio) => ratio == null) || Math.abs(ratios.reduce((sum, ratio) => sum + ratio, 0) - 100) > 0.0001) {
        throw new Error('Tổng tỷ lệ TRAIN, VAL và TEST phải bằng 100%.');
      }
      const body = {
        time_from: toIsoDateTime(input.time_from, 'Từ thời điểm'),
        time_to: toIsoDateTime(input.time_to, 'Đến thời điểm'),
        aggregation: input.aggregation,
        split_strategy: input.split_strategy,
        split_ratio: { TRAIN: ratios[0] / 100, VAL: ratios[1] / 100, TEST: ratios[2] / 100 },
        random_seed: numericValue(input.random_seed),
        notes: input.notes.trim() || null,
      };
      const { data } = await api(`/datasets/${encodeURIComponent(datasetState.datasetId)}/versions`, {
        method: 'POST', body,
      });
      datasetState.versionId = data.dataset_version_id;
      datasetState.recordPage = 1;
      await navigate();
      notify('Đã tạo dataset version.', 'success');
      return true;
    }
    if (form.id === 'tv4-record-filter') {
      datasetState.split = input.split || '';
      datasetState.valid = input.valid || '';
      datasetState.labeled = input.labeled || '';
      datasetState.recordPage = 1;
      await navigate();
      return true;
    }
    if (form.id.startsWith('tv4-label-')) {
      await api(`/datasets/versions/${encodeURIComponent(datasetState.versionId)}/records/${encodeURIComponent(form.dataset.recordId)}/label`, {
        method: 'POST',
        body: { label_id: input.label_id },
      });
      await navigate();
      notify('Đã cập nhật nhãn cho bản ghi.', 'success');
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}

export async function handleTv4Action(button, api, navigate, notify, pageId) {
  const action = button.dataset.action;
  try {
    if (action === 'tv4-select-dataset') {
      datasetState.datasetId = button.dataset.id;
      datasetState.versionId = null;
      datasetState.recordPage = 1;
      await navigate();
      return true;
    }
    if (action === 'tv4-select-version') {
      datasetState.versionId = button.dataset.id;
      datasetState.recordPage = 1;
      await navigate();
      return true;
    }
    if (action === 'tv4-issues-page') {
      qualityState.issuePage = Number(button.dataset.page);
      await navigate();
      return true;
    }
    if (action === 'tv4-audit-page') {
      qualityState.auditPage = Number(button.dataset.page);
      await navigate();
      return true;
    }
    if (action === 'tv4-record-page') {
      datasetState.recordPage = Number(button.dataset.page);
      await navigate();
      return true;
    }
    if (action === 'tv4-confirm-issue' || action === 'tv4-ignore-issue') {
      const operation = action === 'tv4-confirm-issue' ? 'confirm' : 'ignore';
      await api(`/quality/issues/${encodeURIComponent(button.dataset.id)}/${operation}`, {
        method: 'POST', body: {},
      });
      await navigate();
      notify(operation === 'confirm' ? 'Đã xác nhận issue.' : 'Đã bỏ qua issue.', 'success');
      return true;
    }
    if (action === 'tv4-build') {
      if (window.confirm('Build lại sẽ thay thế toàn bộ bản ghi và nhãn hiện có của phiên bản này. Tiếp tục?')) {
        await api(`/datasets/versions/${encodeURIComponent(button.dataset.id)}/build`, { method: 'POST' });
        await navigate();
        notify('Đã build lại dataset version.', 'success');
      }
      return true;
    }
    if (action === 'tv4-freeze') {
      if (window.confirm('Freeze sẽ khóa phiên bản dataset và không thể sửa lại. Tiếp tục?')) {
        await api(`/datasets/versions/${encodeURIComponent(button.dataset.id)}/freeze`, { method: 'POST' });
        await navigate();
        notify('Dataset version đã được freeze.', 'success');
      }
      return true;
    }
    if (action === 'tv4-export') {
      const { data } = await api(`/datasets/versions/${encodeURIComponent(button.dataset.id)}/export.csv`, {
        responseType: 'blob',
      });
      const url = URL.createObjectURL(data);
      const link = document.createElement('a');
      link.href = url;
      link.download = `dataset-${button.dataset.id}.csv`;
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      notify('Đã tải tệp CSV.', 'success');
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}
