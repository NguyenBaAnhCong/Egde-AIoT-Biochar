const state = {
  sqiTab: 'monitor',
  plotId: '',
  definitionId: '',
  from: '',
  to: '',
  scoreId: '',
  datasetId: '',
  alertTab: 'list',
  alertFilters: {},
  alertPage: 1,
  selectedAlert: '',
  selectedRule: null,
  ruleRows: [],
  reportPage: 1,
};

export const tv5Pages = [
  { id: 'tv5-sqi', title: 'Sức khỏe đất · SQI', permission: 'sqi.read', group: 'Quyết định', icon: '◉' },
  { id: 'tv5-alerts', title: 'Cảnh báo & quyết định', permission: 'alert.read', group: 'Quyết định', icon: '⚑' },
  { id: 'tv5-reports', title: 'Báo cáo', permission: 'reporting.read', group: 'Quyết định', icon: '▤' },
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
  const kind = ['READY', 'ACTIVE', 'ACK', 'ACCEPTED', 'DONE', 'VERY_GOOD', 'GOOD'].includes(code)
    ? 'badge-ok'
    : ['FAILED', 'CRITICAL', 'RESOLVED', 'REJECTED', 'POOR'].includes(code)
      ? 'badge-bad'
      : ['OPEN', 'DRAFT', 'MEDIUM', 'FAIR'].includes(code) ? 'badge-warn' : 'badge-info';
  return `<span class="badge ${kind}">${html(value || '—')}</span>`;
}

function options(items, selected, blank = '') {
  const selectedValues = Array.isArray(selected) ? selected.map(String) : [String(selected ?? '')];
  const empty = blank ? `<option value="">${html(blank)}</option>` : '';
  return empty + items.map(([value, label]) => `<option value="${html(value)}" ${selectedValues.includes(String(value)) ? 'selected' : ''}>${html(label)}</option>`).join('');
}

function table(headers, rows, empty) {
  return `<div class="table-wrap"><table class="table"><thead><tr>${headers.map((header) => `<th>${header}</th>`).join('')}</tr></thead>
    <tbody>${rows || `<tr><td class="empty muted" colspan="${headers.length}">${empty}</td></tr>`}</tbody></table></div>`;
}

function pager(action, meta, page) {
  const last = Math.max(1, Math.ceil((meta?.total || 0) / (meta?.limit || 20)));
  if (last < 2) return '';
  return `<div class="tv5-pager">
    <button class="btn btn-sm" data-action="${action}" data-page="${page - 1}" ${page <= 1 ? 'disabled' : ''}>Trước</button>
    <span class="small muted">Trang ${page}/${last} · ${numberText(meta.total, 0)} mục</span>
    <button class="btn btn-sm" data-action="${action}" data-page="${page + 1}" ${page >= last ? 'disabled' : ''}>Tiếp</button>
  </div>`;
}

function stat(label, value, tone = '') {
  return `<article class="stat ${tone}"><div class="stat-label">${html(label)}</div><div class="stat-value">${html(value ?? '—')}</div></article>`;
}

export async function renderTv5Page(pageId, api, user) {
  if (pageId === 'tv5-sqi') return renderSqi(api, user);
  if (pageId === 'tv5-alerts') return renderAlerts(api, user);
  if (pageId === 'tv5-reports') return renderReports(api, user);
  return '<div class="card">Không tìm thấy trang TV5.</div>';
}

async function renderSqi(api, user) {
  const [{ data: plots }, { data: config }] = await Promise.all([
    api('/tv5/sqi/plots'),
    api('/tv5/sqi/configuration'),
  ]);
  const writable = user.permissions.includes('sqi.write');
  if (state.sqiTab === 'configuration') return renderSqiConfiguration(config, writable, user);

  if (!plots.length) {
    return `<div class="tv5-page"><div class="page-header"><div><h1>Sức khỏe đất – SQI</h1>
      <p class="muted">Tính và theo dõi chỉ số theo cấu hình, ô đất và dataset đã xây dựng.</p></div></div>
      <article class="card empty muted">Chưa có điểm SQI. Hãy tính điểm từ phiên bản dataset BUILT/FROZEN trong mục Cấu hình SQI.</article>
      ${writable ? '<button class="btn btn-primary" data-action="tv5-sqi-tab" data-tab="configuration">Mở cấu hình SQI</button>' : ''}</div>`;
  }

  const currentPlot = plots.find((row) => row.plot_id === state.plotId) || plots[0];
  const plotVersions = plots.filter((row) => row.plot_id === currentPlot.plot_id);
  const activeVersion = plotVersions.find((row) => row.definition_id === state.definitionId)
    || plotVersions.find((row) => row.version_code === config.definitions.find((item) => item.status === 'ACTIVE')?.version_code)
    || plotVersions[0];
  state.plotId = currentPlot.plot_id;
  state.definitionId = activeVersion.definition_id;
  const from = state.from || activeVersion.first_day;
  const to = state.to || activeVersion.last_day;
  const query = new URLSearchParams({
    plotId: currentPlot.plot_id,
    definitionId: activeVersion.definition_id,
    from,
    to,
  });
  const { data: scores } = await api(`/tv5/sqi/scores?${query}`);
  const selected = state.scoreId ? scores.find((row) => row.sqi_score_id === state.scoreId) : null;
  let detail = null;
  if (selected) {
    const response = await api(`/tv5/sqi/scores/${encodeURIComponent(selected.sqi_score_id)}`);
    detail = response.data;
  } else {
    state.scoreId = '';
  }

  const plotOptions = [...new Map(plots.map((row) => [row.plot_id, [row.plot_id, `${row.site_code} · ${row.plot_code}`]])).values()];
  const historyRows = scores.map((row) => `<tr>
    <td><button class="btn btn-sm" data-action="tv5-sqi-score" data-id="${html(row.sqi_score_id)}">${html(row.day)}</button></td>
    <td>${numberText(row.sqi_value, 4)}</td><td>${badge(row.health_class)}</td>
    <td>${numberText(row.coverage_pct)}%</td><td>${numberText(row.n_observations, 0)}</td>
    <td>${html(row.treatment_code || '—')}</td></tr>`).join('');
  const comparisons = await api(`/tv5/sqi/comparison?definitionId=${encodeURIComponent(activeVersion.definition_id)}`);
  const comparisonRows = comparisons.data.map((row) => `<tr>
    <td>${html(row.treatment_code)} · ${html(row.treatment_name)}</td><td>${numberText(row.n_days, 0)}</td>
    <td>${numberText(row.mean_sqi, 4)}</td><td>${numberText(row.sd_sqi, 4)}</td>
    <td>${numberText(row.min_sqi, 4)} – ${numberText(row.max_sqi, 4)}</td>
    <td>${badge(row.dominant_class)}</td></tr>`).join('');

  return `<div class="tv5-page">
    <div class="page-header"><div><h1>Sức khỏe đất – SQI</h1><p class="muted">Điểm, phân loại, độ phủ, chi tiết chỉ tiêu và so sánh nghiệm thức.</p></div>
      <div class="tv5-tabs">
        <button class="btn btn-primary" type="button">Giám sát</button>
        <button class="btn" data-action="tv5-sqi-tab" data-tab="configuration">Cấu hình SQI</button>
      </div>
    </div>
    <article class="card">
      <form class="tv5-toolbar" id="tv5-sqi-filter">
        <label class="field"><span class="field-label">Ô đất</span><select name="plotId">${options(plotOptions, currentPlot.plot_id)}</select></label>
        <label class="field"><span class="field-label">Phiên bản SQI</span><select name="definitionId">${options(plotVersions.map((row) => [row.definition_id, row.version_code]), activeVersion.definition_id)}</select></label>
        <label class="field"><span class="field-label">Từ ngày</span><input name="from" type="date" value="${html(from)}" required></label>
        <label class="field"><span class="field-label">Đến ngày</span><input name="to" type="date" value="${html(to)}" required></label>
        <button class="btn btn-primary" type="submit">Lọc</button>
      </form>
    </article>
    ${scores.length ? renderSqiChart(scores) : '<article class="card empty muted">Không có điểm SQI trong khoảng ngày đã chọn.</article>'}
    ${selected && detail ? `<article class="card"><div class="card-head"><div><h2>Chi tiết chỉ tiêu · ${html(selected.day)}</h2><p class="small muted">${html(detail.version_code)}</p></div>
      <button class="btn btn-sm" data-action="tv5-sqi-score" data-id="">Đóng</button></div>
      ${table(['Chỉ tiêu', 'Nguồn', 'Giá trị', 'Điểm chuẩn hóa', 'Trọng số', 'Điểm có trọng số'],
        detail.indicators.map((item) => `<tr><td>${html(item.name)}</td><td>${html(item.source)}</td>
          <td>${numberText(item.raw_value)} ${html(item.unit || '')}</td><td>${numberText(item.score, 4)}</td>
          <td>${numberText(item.weight, 4)}</td><td>${numberText(item.weighted_score, 4)}</td></tr>`).join(''),
        'Không có dữ liệu chỉ tiêu cho điểm này.')}</article>` : ''}
    <article class="card"><div class="card-head"><h2>Dữ liệu theo ngày</h2></div>
      ${table(['Ngày', 'SQI', 'Phân loại', 'Độ phủ', 'Số mẫu', 'Nghiệm thức'], historyRows, 'Chưa có điểm SQI.')}</article>
    <article class="card"><div class="card-head"><h2>So sánh theo nghiệm thức</h2></div>
      ${table(['Nghiệm thức', 'Số ngày', 'SQI trung bình', 'Độ lệch chuẩn', 'Min – Max', 'Phân loại chính'], comparisonRows, 'Chưa có dữ liệu so sánh cho phiên bản này.')}</article>
  </div>`;
}

function renderSqiChart(scores) {
  const points = scores.filter((row) => row.sqi_value != null);
  if (!points.length) return '<article class="card empty muted">Chưa có điểm để vẽ biểu đồ.</article>';
  const date = (value) => new Date(`${value}T00:00:00Z`).getTime();
  const first = date(points[0].day);
  const span = date(points.at(-1).day) - first;
  const coordinates = points.map((row, index) => ({
    ...row,
    x: span ? 50 + 660 * (date(row.day) - first) / span : 380 + (index - (points.length - 1) / 2) * 28,
    y: 205 - 170 * Number(row.sqi_value),
  }));
  const polyline = coordinates.map((point) => `${point.x},${point.y}`).join(' ');
  const ticks = [...new Set([0, .25, .5, .75, 1].map((fraction) => Math.round((points.length - 1) * fraction)))];
  const latest = points.at(-1);
  return `<article class="card"><div class="tv5-chart-summary"><span>Điểm gần nhất</span>
    <strong>${numberText(latest.sqi_value, 4)}</strong>${badge(latest.health_class)}
    <span>${coordinates.length} ngày có điểm</span></div>
    <div class="tv5-chart-wrap"><svg class="tv5-chart" viewBox="0 0 760 244" role="img" aria-label="Biểu đồ SQI theo ngày">
      ${[1, .75, .5, .25, 0].map((value) => {
    const y = 205 - value * 170;
    return `<g><line x1="48" x2="720" y1="${y}" y2="${y}" stroke="#dfe9e3"></line>
      <text x="42" y="${y + 4}" text-anchor="end">${numberText(value, 2)}</text></g>`;
  }).join('')}
      <polyline points="${polyline}" fill="none" stroke="var(--primary)" stroke-width="2.5"></polyline>
      ${coordinates.map((point) => `<circle cx="${point.x}" cy="${point.y}" r="4" fill="white" stroke="var(--primary)" stroke-width="2">
        <title>${html(point.day)} · ${numberText(point.sqi_value, 4)}</title></circle>`).join('')}
      ${ticks.map((index) => `<text x="${coordinates[index].x}" y="230" text-anchor="middle">${html(points[index].day)}</text>`).join('')}
    </svg></div>
  </article>`;
}

function renderSqiConfiguration(config, writable, user) {
  const definitions = config.definitions || [];
  const definition = definitions.find((row) => row.definition_id === state.definitionId) || definitions[0];
  if (definition) state.definitionId = definition.definition_id;
  const dataset = (config.datasets || []).find((row) => row.dataset_version_id === state.datasetId) || config.datasets?.[0];
  if (dataset) state.datasetId = dataset.dataset_version_id;
  const datasetWrite = user.permissions.includes('dataset.write');
  const indicators = definition?.indicators || [];
  const classes = definition?.classes || [];
  const indicatorRows = indicators.map((row, index) => indicatorEditor(row, index, config)).join('');
  const classRows = classes.map((row, index) => classEditor(row, index, config)).join('');
  const definitionsRows = definitions.map((row) => `<tr><td><button class="btn btn-sm" data-action="tv5-definition-select" data-id="${html(row.definition_id)}">${html(row.version_code)}</button></td>
    <td>${html(row.name)}</td><td>${badge(row.status)}</td><td>${numberText(row.min_indicator_coverage_pct)}%</td>
    <td>${numberText(row.indicators?.length, 0)}</td><td>${html(dateText(row.created_at))}</td></tr>`).join('');
  const currentDataset = dataset
    ? `${dataset.dataset_code} v${dataset.version_no} · ${dataset.status}`
    : 'Chưa có dataset BUILT/FROZEN';
  return `<div class="tv5-page">
    <div class="page-header"><div><h1>Sức khỏe đất – SQI</h1><p class="muted">Mỗi lần sửa tạo phiên bản nháp mới; phiên bản ACTIVE hiện tại được giữ nguyên.</p></div>
      <div class="tv5-tabs"><button class="btn" data-action="tv5-sqi-tab" data-tab="monitor">Giám sát</button><button class="btn btn-primary">Cấu hình SQI</button></div></div>
    <article class="card"><div class="card-head"><div><h2>Cấu hình phiên bản</h2><p class="small muted">Chọn phiên bản để xem chỉ tiêu, ngưỡng và chạy tính điểm.</p></div></div>
      ${table(['Mã', 'Tên', 'Trạng thái', 'Độ phủ tối thiểu', 'Số chỉ tiêu', 'Ngày tạo'], definitionsRows, 'Chưa có phiên bản SQI.')}
      ${definition ? `<div class="tv5-definition-detail"><h3>${html(definition.version_code)} · ${html(definition.name)} ${badge(definition.status)}</h3>
        ${table(['Chỉ tiêu', 'Nguồn', 'Cách chấm', 'Giới hạn', 'Khoảng tối ưu', 'Trọng số'], indicators.map((item) => `<tr>
          <td>${html(item.parameter_code)} · ${html(item.name_vi)}</td><td>${html(item.source)}</td><td>${html(item.scoring_function)}</td>
          <td>${numberText(item.lower_limit)} – ${numberText(item.upper_limit)}</td>
          <td>${item.optimum_low == null ? '—' : `${numberText(item.optimum_low)} – ${numberText(item.optimum_high)}`}</td>
          <td>${numberText(item.weight, 4)}</td></tr>`).join(''), 'Phiên bản chưa có chỉ tiêu.')}
        ${table(['Phân loại', 'Từ', 'Đến'], classes.map((item) => `<tr><td>${html(item.class_code)}</td>
          <td>${numberText(item.min_value, 4)}</td><td>${numberText(item.max_value, 4)}</td></tr>`).join(''), 'Phiên bản chưa có ngưỡng phân loại.')}
        ${writable ? `<form class="tv5-toolbar" id="tv5-calculate">
          <label class="field"><span class="field-label">Dataset version</span><select name="dataset" required>${options(
    (config.datasets || []).map((item) => [item.dataset_version_id, `${item.dataset_code} v${item.version_no} · ${item.status}`]),
    dataset?.dataset_version_id, 'Chọn dataset')}</select></label>
          ${datasetWrite ? '<label class="tv5-check"><input type="checkbox" name="label"> Gán nhãn dataset</label>' : ''}
          <button class="btn btn-primary" type="submit" ${dataset ? '' : 'disabled'}>Tính SQI</button>
          ${definition.status === 'DRAFT' ? `<button class="btn" type="button" data-action="tv5-sqi-activate" data-id="${html(definition.definition_id)}">Kích hoạt phiên bản</button>` : ''}
          <span class="small muted">Dataset hiện chọn: ${html(currentDataset)}</span>
        </form>` : ''}</div>` : ''}
    </article>
    ${writable ? `<article class="card"><div class="card-head"><div><h2>Tạo phiên bản SQI nháp</h2>
      <p class="small muted">Bắt đầu từ cấu hình đang chọn, chỉnh chỉ tiêu hoặc ngưỡng rồi tạo mã phiên bản mới.</p></div></div>
      <form class="form" id="tv5-definition-create">
        <div class="tv5-form-grid">
          <label class="field"><span class="field-label">Mã phiên bản</span><input name="code" required maxlength="32" pattern="[A-Za-z0-9._-]+" placeholder="SQI-v2.0"></label>
          <label class="field"><span class="field-label">Tên phiên bản</span><input name="name" required maxlength="255"></label>
          <label class="field"><span class="field-label">Độ phủ tối thiểu (%)</span><input name="coverage" type="number" min="0" max="100" step="any" value="${html(definition?.min_indicator_coverage_pct ?? 70)}" required></label>
          <label class="field tv5-wide"><span class="field-label">Mô tả</span><input name="description" maxlength="2000"></label>
        </div>
        <fieldset><legend>Chỉ tiêu và trọng số</legend><div id="tv5-indicator-rows">${indicatorRows}</div>
          <button class="btn btn-sm" type="button" data-action="tv5-add-indicator">Thêm chỉ tiêu</button></fieldset>
        <fieldset><legend>Ngưỡng phân loại</legend><div id="tv5-class-rows">${classRows}</div>
          <p class="small muted">Các mức phải liền nhau và phủ từ 0 đến 1.0001.</p>
          <button class="btn btn-sm" type="button" data-action="tv5-add-class">Thêm mức</button></fieldset>
        <button class="btn btn-primary" type="submit">Tạo bản nháp</button>
      </form></article>` : ''}
  </div>`;
}

function indicatorEditor(row = {}, index, config) {
  const functionOptions = [['MORE_IS_BETTER', 'Càng cao càng tốt'], ['LESS_IS_BETTER', 'Càng thấp càng tốt'], ['OPTIMUM', 'Khoảng tối ưu']];
  const field = (key, label, value, required = true) => `<label class="field"><span class="field-label">${label}</span>
    <input data-field="${key}" type="number" step="any" value="${html(value ?? '')}" ${required ? 'required' : ''}></label>`;
  return `<div class="tv5-editor-row" data-indicator-row>
    <label class="field"><span class="field-label">Chỉ tiêu</span><select data-field="parameter_code" required>${options(
    (config.parameters || []).map((item) => [item.code, `${item.code} · ${item.name}`]), row.parameter_code, 'Chọn chỉ tiêu')}</select></label>
    <label class="field"><span class="field-label">Nguồn</span><select data-field="source">${options([['SENSOR', 'Cảm biến'], ['LAB', 'Phòng thí nghiệm']], row.source || 'SENSOR')}</select></label>
    <label class="field"><span class="field-label">Cách chấm</span><select data-field="scoring_function">${options(functionOptions, row.scoring_function || 'MORE_IS_BETTER')}</select></label>
    ${field('lower_limit', 'Giới hạn dưới', row.lower_limit)}${field('upper_limit', 'Giới hạn trên', row.upper_limit)}
    ${field('weight', 'Trọng số', row.weight ?? 0.1)}
    ${field('optimum_low', 'Tối ưu từ', row.optimum_low, false)}${field('optimum_high', 'Tối ưu đến', row.optimum_high, false)}
    <button class="btn btn-sm" type="button" data-action="tv5-remove-indicator" aria-label="Xóa chỉ tiêu ${index + 1}">Xóa</button>
  </div>`;
}

function classEditor(row = {}, index, config) {
  return `<div class="tv5-editor-row tv5-class-row" data-class-row>
    <label class="field"><span class="field-label">Phân loại</span><select data-field="class_code" required>${options(
    (config.labels || []).map((item) => [item.code, `${item.code} · ${item.name}`]), row.class_code, 'Chọn phân loại')}</select></label>
    <label class="field"><span class="field-label">Từ</span><input data-field="min_value" type="number" min="0" max="1" step="any" value="${html(row.min_value ?? '')}" required></label>
    <label class="field"><span class="field-label">Đến</span><input data-field="max_value" type="number" min="0" max="1.0001" step="any" value="${html(row.max_value ?? '')}" required></label>
    <button class="btn btn-sm" type="button" data-action="tv5-remove-class" aria-label="Xóa mức ${index + 1}">Xóa</button>
  </div>`;
}

async function renderAlerts(api, user) {
  const writable = user.permissions.includes('alert.write');
  if (state.alertTab === 'rules') {
    const { data: rules } = await api('/tv5/alert-rules');
    state.ruleRows = rules;
    return renderRules(rules, writable);
  }
  const query = new URLSearchParams({ ...state.alertFilters, page: String(state.alertPage), limit: '20' });
  const [result, { data: summary }] = await Promise.all([
    api(`/tv5/alerts?${query}`),
    api('/tv5/alerts/summary'),
  ]);
  const rows = result.data;
  const selected = rows.find((row) => row.alert_id === state.selectedAlert);
  if (!selected) state.selectedAlert = '';
  const statusOptions = [['OPEN', 'Đang mở'], ['ACK', 'Đã xác nhận'], ['RESOLVED', 'Đã giải quyết']];
  const severityOptions = [['LOW', 'Thấp'], ['MEDIUM', 'Trung bình'], ['HIGH', 'Cao'], ['CRITICAL', 'Khẩn cấp']];
  const sourceOptions = [['SENSOR', 'Cảm biến'], ['SQI', 'SQI'], ['ML', 'Mô hình AI'], ['DEVICE', 'Thiết bị'], ['DATA_QUALITY', 'Chất lượng dữ liệu']];
  const alertRows = rows.map((row) => `<tr><td><button class="btn btn-sm" data-action="tv5-alert-select" data-id="${html(row.alert_id)}">${html(row.message)}</button></td>
    <td>${html(row.plot_code || 'Toàn hệ thống')}</td><td>${dateText(row.created_at)}</td>
    <td>${badge(row.severity)}</td><td>${badge(row.status)}</td></tr>`).join('');
  const detail = selected ? renderAlertDetail(selected, writable) : '';
  return `<div class="tv5-page"><div class="page-header"><div><h1>Cảnh báo & quyết định</h1>
    <p class="muted">Theo dõi mức độ, nguồn, bằng chứng SQI/AI và hành động xử lý.</p></div>
    <div class="tv5-tabs"><button class="btn btn-primary">Cảnh báo</button>
      <button class="btn" data-action="tv5-alert-tab" data-tab="rules">Luật cảnh báo</button></div></div>
    <div class="grid-3">${stat('Đang mở', summary.open, 'stat-warn')}${stat('Ưu tiên cao chưa giải quyết', summary.urgent, 'stat-bad')}${stat('Đã giải quyết', summary.resolved, 'stat-ok')}</div>
    <article class="card"><div class="card-head"><h2>Danh sách cảnh báo</h2></div>
      <form class="tv5-toolbar" id="tv5-alert-filter">
        <label class="field"><span class="field-label">Trạng thái</span><select name="status">${options(statusOptions, state.alertFilters.status, 'Tất cả')}</select></label>
        <label class="field"><span class="field-label">Mức độ</span><select name="severity">${options(severityOptions, state.alertFilters.severity, 'Tất cả')}</select></label>
        <label class="field"><span class="field-label">Nguồn</span><select name="source">${options(sourceOptions, state.alertFilters.source, 'Tất cả')}</select></label>
        <button class="btn btn-primary" type="submit">Lọc</button></form>
      ${table(['Cảnh báo', 'Ô đất', 'Thời điểm', 'Mức độ', 'Trạng thái'], alertRows, 'Không có cảnh báo phù hợp.')}
      ${pager('tv5-alert-page', result.meta, state.alertPage)}</article>
    ${detail}
  </div>`;
}

function renderAlertDetail(row, writable) {
  const recos = row.recommendations || [];
  const evidence = row.evidence && typeof row.evidence === 'object'
    ? Object.entries(row.evidence).map(([key, value]) => `<div><dt>${html(key)}</dt><dd>${html(typeof value === 'object' ? JSON.stringify(value) : value)}</dd></div>`).join('')
    : '';
  const recommendationRows = recos.map((item) => `<tr><td>${html(item.action)}</td><td>${html(item.rationale || '—')}</td>
    <td>${badge(item.status)}</td><td>${html(item.decidedBy || '—')}${item.decidedAt ? `<div class="small muted">${dateText(item.decidedAt)}</div>` : ''}</td>
    <td>${writable && item.status === 'PROPOSED' ? `<button class="btn btn-sm" data-action="tv5-recommendation" data-id="${html(item.id)}" data-status="ACCEPTED">Chấp nhận</button>
      <button class="btn btn-sm" data-action="tv5-recommendation" data-id="${html(item.id)}" data-status="REJECTED">Từ chối</button>`
      : writable && item.status === 'ACCEPTED' ? `<button class="btn btn-sm" data-action="tv5-recommendation" data-id="${html(item.id)}" data-status="DONE">Hoàn thành</button>` : '—'}</td></tr>`).join('');
  return `<article class="card"><div class="card-head"><div><h2>${html(row.message)}</h2>
    <p class="small muted">${html(row.plot_code || 'Toàn hệ thống')} · ${dateText(row.created_at)} · ${badge(row.source)} ${badge(row.severity)}</p></div></div>
    ${row.acknowledged_by ? `<p>Đã xác nhận bởi ${html(row.acknowledged_by)} · ${dateText(row.acknowledged_at)}</p>` : ''}
    ${row.resolved_by ? `<p>Đã giải quyết bởi ${html(row.resolved_by)} · ${dateText(row.resolved_at)} · ${html(row.resolution_note)}</p>` : ''}
    ${evidence ? `<details><summary>Bằng chứng</summary><dl class="tv5-evidence">${evidence}</dl></details>` : ''}
    ${writable && row.status === 'OPEN' ? `<button class="btn btn-primary" data-action="tv5-alert-ack" data-id="${html(row.alert_id)}">Xác nhận cảnh báo</button>` : ''}
    ${writable && row.status === 'ACK' ? `<form class="tv5-toolbar" id="tv5-alert-resolve" data-alert-id="${html(row.alert_id)}">
      <label class="field tv5-grow"><span class="field-label">Ghi chú xử lý</span><input name="note" required maxlength="2000"></label>
      <button class="btn btn-primary" type="submit">Đánh dấu đã giải quyết</button></form>` : ''}
    <h3>Khuyến nghị</h3>${table(['Đề xuất', 'Lý do', 'Trạng thái', 'Người quyết định', 'Thao tác'], recommendationRows, 'Chưa có khuyến nghị liên quan.')}</article>`;
}

function renderRules(rules, writable) {
  const rows = rules.map((row) => `<tr><td>${html(row.rule_code)}</td><td>${html(row.name)}</td>
    <td>${html(row.source)} · ${html(row.parameter_code || '—')}</td><td>${html(row.condition)}</td>
    <td>${badge(row.severity)}</td><td>${row.is_active ? badge('Đang bật') : badge('Tắt')}</td>
    <td><button class="btn btn-sm" data-action="tv5-rule-edit" data-id="${html(row.rule_id)}">${writable ? 'Chỉnh sửa' : 'Xem'}</button></td></tr>`).join('');
  const selected = state.selectedRule;
  const editor = selected ? renderRuleEditor(selected, writable) : '';
  return `<div class="tv5-page"><div class="page-header"><div><h1>Cảnh báo & quyết định</h1>
    <p class="muted">Luật sensor, SQI, ML và thiết bị; đánh giá luật có hỗ trợ bằng chứng.</p></div>
    <div class="tv5-tabs"><button class="btn" data-action="tv5-alert-tab" data-tab="list">Cảnh báo</button><button class="btn btn-primary">Luật cảnh báo</button></div></div>
    ${writable ? `<article class="card"><h2>Đánh giá luật</h2>
      <form class="tv5-toolbar" id="tv5-alert-evaluate">
        <label class="field"><span class="field-label">Thời điểm (giờ Việt Nam)</span><input name="at" type="datetime-local"></label>
        <button class="btn btn-primary" type="submit">Đánh giá ngay</button>
        <span class="small muted">Job tự động có thể bật trong cấu hình máy chủ.</span></form></article>` : ''}
    <article class="card"><div class="card-head"><h2>Luật cảnh báo</h2>
      ${writable ? '<button class="btn btn-primary" data-action="tv5-rule-add">Thêm luật</button>' : ''}</div>
      ${table(['Mã', 'Tên', 'Nguồn', 'Điều kiện', 'Mức độ', 'Trạng thái', ''], rows, 'Chưa có luật cảnh báo.')}</article>${editor}
  </div>`;
}

function renderRuleEditor(row, writable) {
  const sources = [['SENSOR', 'Cảm biến'], ['SQI', 'SQI'], ['ML', 'Mô hình AI'], ['DEVICE', 'Thiết bị']];
  const conditions = [['LT', 'Thấp hơn ngưỡng'], ['GT', 'Cao hơn ngưỡng'], ['OUTSIDE', 'Ngoài khoảng'], ['CLASS_IN', 'Thuộc nhóm phân loại'], ['ANOMALY', 'Bất thường'], ['OFFLINE', 'Mất kết nối']];
  const severities = [['LOW', 'Thấp'], ['MEDIUM', 'Trung bình'], ['HIGH', 'Cao'], ['CRITICAL', 'Khẩn cấp']];
  const categories = [['IRRIGATION', 'Tưới tiêu'], ['FERTILIZATION', 'Bón phân'], ['BIOCHAR_DOSE', 'Liều Biochar'], ['LIMING', 'Bón vôi'], ['DRAINAGE', 'Thoát nước'], ['DEVICE_MAINTENANCE', 'Bảo trì thiết bị'], ['RECALIBRATION', 'Hiệu chuẩn'], ['OTHER', 'Khác']];
  const parameters = ['PH', 'EC', 'MOISTURE', 'SOIL_TEMP', 'N', 'P', 'K'].map((value) => [value, value]);
  const selectedClasses = Array.isArray(row.class_values) ? row.class_values : [];
  return `<article class="card" id="tv5-rule-editor"><div class="card-head"><h2>${row.rule_id ? 'Chỉnh sửa luật' : 'Thêm luật'}</h2>
    <button class="btn btn-sm" data-action="tv5-rule-close">Đóng</button></div>
    <form class="form" id="tv5-rule-form">
      <div class="tv5-form-grid">
        <label class="field"><span class="field-label">Mã luật</span><input name="code" required maxlength="32" value="${html(row.rule_code || '')}"></label>
        <label class="field"><span class="field-label">Tên luật</span><input name="name" required maxlength="255" value="${html(row.name || '')}"></label>
        <label class="field"><span class="field-label">Nguồn</span><select name="source">${options(sources, row.source || 'SENSOR')}</select></label>
        <label class="field"><span class="field-label">Điều kiện</span><select name="condition">${options(conditions, row.condition || 'LT')}</select></label>
        <label class="field"><span class="field-label">Thông số (luật sensor)</span><select name="parameter">${options(parameters, row.parameter_code || 'PH')}</select></label>
        <label class="field"><span class="field-label">Mức độ</span><select name="severity">${options(severities, row.severity || 'MEDIUM')}</select></label>
        <label class="field"><span class="field-label">Ngưỡng dưới (LT/OUTSIDE)</span><input name="low" type="number" step="any" value="${html(row.threshold_low ?? '')}"></label>
        <label class="field"><span class="field-label">Ngưỡng trên (GT/OUTSIDE/ANOMALY)</span><input name="high" type="number" step="any" value="${html(row.threshold_high ?? '')}"></label>
        <label class="field"><span class="field-label">Phân loại (CLASS_IN)</span><select name="classes" multiple>${options(
    [['VERY_GOOD', 'Rất tốt'], ['GOOD', 'Tốt'], ['FAIR', 'Trung bình'], ['POOR', 'Kém']]
      .map(([value, label]) => [value, label]), selectedClasses)}</select></label>
        <label class="field"><span class="field-label">Cửa sổ đánh giá (phút)</span><input name="windowMinutes" type="number" min="1" max="10080" value="${html(row.window_minutes ?? 60)}" required></label>
        <label class="field"><span class="field-label">Chờ giữa cảnh báo (phút)</span><input name="cooldownMinutes" type="number" min="0" max="10080" value="${html(row.cooldown_minutes ?? 360)}" required></label>
        <label class="field"><span class="field-label">Nhóm khuyến nghị</span><select name="category">${options(categories, row.recommendation_category || 'OTHER')}</select></label>
        <label class="field"><span class="field-label">Áp dụng cho ô (bỏ trống = tất cả)</span><input name="plotId" value="${html(row.plot_id || '')}" placeholder="UUID"></label>
        <label class="field tv5-wide"><span class="field-label">Mẫu khuyến nghị</span><textarea name="recommendation" maxlength="2000">${html(row.recommendation_template || '')}</textarea></label>
        <label class="tv5-check"><input name="active" type="checkbox" ${row.is_active === false ? '' : 'checked'}> Bật luật</label>
      </div>
      <p class="small muted">Với luật SQI, CLASS_IN chọn một hoặc nhiều lớp. Với luật ML, ngưỡng bất thường nằm trong 0–1. OFFLINE không cần ngưỡng.</p>
      <button class="btn btn-primary" type="submit" ${writable ? '' : 'disabled'}>Lưu luật</button>
    </form></article>`;
}

async function renderReports(api, user) {
  const writable = user.permissions.includes('reporting.write');
  const requests = [
    api(`/tv5/reports?page=${state.reportPage}&limit=20`),
    api('/tv5/reports/kpis'),
  ];
  if (writable) requests.push(api('/tv5/reports/options'));
  const responses = await Promise.all(requests);
  const history = responses[0];
  const kpis = responses[1].data;
  const reportOptions = writable ? responses[2].data : { experiments: [], treatments: [], seasons: [] };
  const reportTypes = [['TECHNICAL', 'Kỹ thuật'], ['ECONOMIC', 'Kinh tế'], ['ENVIRONMENTAL', 'Môi trường']];
  const reportRows = history.data.map((row) => `<tr><td>${html(row.title)}</td><td>${dateText(row.created_at)}</td>
    <td>${html(row.report_type)}</td><td>${html(row.file_format || '—')}</td><td>${badge(row.status)}
      ${row.error ? `<div class="small muted">${html(row.error)}</div>` : ''}</td>
    <td>${row.status === 'READY' ? `<button class="btn btn-sm" data-action="tv5-report-download" data-id="${html(row.report_id)}" data-format="${html(row.file_format)}">Tải tệp</button>` : '—'}</td></tr>`).join('');
  const kpiRows = kpis.map((row) => `<tr><td>${html(row.name_vi)}</td>
    <td>${numberText(row.target_value)} ${html(row.unit)}</td><td>${numberText(row.current_value)}</td>
    <td>${row.passed == null ? '—' : badge(row.passed ? 'Đạt' : 'Chưa đạt')}</td>
    <td>${numberText(row.measured_value)}</td></tr>`).join('');
  const experimentOptions = (reportOptions.experiments || []).map((row) => [row.experiment_id, `${row.experiment_code} · ${row.title}`]);
  const treatmentOptions = (reportOptions.treatments || []).map((row) => [
    row.treatment_id, `${row.treatment_code} · ${row.name} (${row.experiment_id})`,
  ]);
  const seasonOptions = (reportOptions.seasons || []).map((row) => [
    row.crop_season_id, `${row.season_code} · ${row.plot_code} (${row.experiment_id})`,
  ]);
  return `<div class="tv5-page"><div class="page-header"><div><h1>Báo cáo</h1>
    <p class="muted">Tổng hợp SQI kỹ thuật, hiệu quả kinh tế và lượng carbon lưu giữ.</p></div></div>
    ${writable ? `<article class="card"><div class="card-head"><h2>Tạo báo cáo</h2></div>
      <form class="form" id="tv5-create-report"><div class="tv5-form-grid">
        <label class="field"><span class="field-label">Loại báo cáo</span><select name="type">${options(reportTypes, 'TECHNICAL')}</select></label>
        <label class="field"><span class="field-label">Thí nghiệm</span><select name="experiment" required>${options(experimentOptions, '', 'Chọn thí nghiệm')}</select></label>
        <label class="field"><span class="field-label">Nghiệm thức</span><select name="treatment">${options(treatmentOptions, '', 'Tất cả nghiệm thức')}</select></label>
        <label class="field"><span class="field-label">Mùa vụ</span><select name="season">${options(seasonOptions, '', 'Tất cả mùa vụ')}</select></label>
        <label class="field"><span class="field-label">Từ ngày (chỉ báo cáo kỹ thuật)</span><input name="from" type="date"></label>
        <label class="field"><span class="field-label">Đến ngày (chỉ báo cáo kỹ thuật)</span><input name="to" type="date"></label>
        <label class="field"><span class="field-label">Định dạng</span><select name="format">${options([['XLSX', 'Excel (.xlsx)'], ['PDF', 'PDF']], 'XLSX')}</select></label>
      </div><button class="btn btn-primary" type="submit">Tạo báo cáo</button></form></article>` : ''}
    <article class="card"><div class="card-head"><h2>Lịch sử báo cáo</h2></div>
      ${table(['Tên', 'Thời điểm', 'Loại', 'Định dạng', 'Trạng thái', 'Tệp'], reportRows, 'Chưa có báo cáo.')}
      ${pager('tv5-report-page', history.meta, state.reportPage)}</article>
    <article class="card"><div class="card-head"><h2>KPI nghiệm thu</h2></div>
      ${table(['Chỉ tiêu', 'Mục tiêu', 'Hiện tại', 'Kết quả', 'Snapshot gần nhất'], kpiRows, 'Chưa có KPI.')}</article>
  </div>`;
}

export async function handleTv5Submit(form, api, navigate, notify, user) {
  try {
    if (form.id === 'tv5-sqi-filter') {
      const values = Object.fromEntries(new FormData(form));
      state.plotId = values.plotId;
      state.definitionId = values.definitionId;
      state.from = values.from;
      state.to = values.to;
      state.scoreId = '';
      await navigate();
      return true;
    }
    if (form.id === 'tv5-calculate') {
      const input = Object.fromEntries(new FormData(form));
      await api('/tv5/sqi/calculate', {
        method: 'POST',
        body: {
          definition: state.definitionId,
          dataset: input.dataset,
          label: Boolean(input.label) && user.permissions.includes('dataset.write'),
        },
      });
      await navigate();
      notify('Đã tính SQI cho dataset đã chọn.', 'success');
      return true;
    }
    if (form.id === 'tv5-definition-create') {
      const input = Object.fromEntries(new FormData(form));
      const indicators = [...form.querySelectorAll('[data-indicator-row]')].map((row) => {
        const get = (field) => row.querySelector(`[data-field="${field}"]`)?.value ?? '';
        const functionName = get('scoring_function');
        return {
          parameter_code: get('parameter_code'),
          source: get('source'),
          scoring_function: functionName,
          lower_limit: Number(get('lower_limit')),
          upper_limit: Number(get('upper_limit')),
          weight: Number(get('weight')),
          optimum_low: functionName === 'OPTIMUM' ? Number(get('optimum_low')) : null,
          optimum_high: functionName === 'OPTIMUM' ? Number(get('optimum_high')) : null,
        };
      });
      const classes = [...form.querySelectorAll('[data-class-row]')].map((row) => ({
        class_code: row.querySelector('[data-field="class_code"]').value,
        min_value: Number(row.querySelector('[data-field="min_value"]').value),
        max_value: Number(row.querySelector('[data-field="max_value"]').value),
      }));
      await api('/tv5/sqi/definitions', {
        method: 'POST',
        body: { ...input, coverage: Number(input.coverage), indicators, classes },
      });
      state.sqiTab = 'configuration';
      await navigate();
      notify('Đã tạo phiên bản SQI nháp.', 'success');
      return true;
    }
    if (form.id === 'tv5-alert-filter') {
      const values = Object.fromEntries(new FormData(form));
      state.alertFilters = Object.fromEntries(Object.entries(values).filter(([, value]) => value));
      state.alertPage = 1;
      state.selectedAlert = '';
      await navigate();
      return true;
    }
    if (form.id === 'tv5-alert-resolve') {
      const { note } = Object.fromEntries(new FormData(form));
      await api(`/tv5/alerts/${encodeURIComponent(form.dataset.alertId)}`, {
        method: 'PATCH', body: { status: 'RESOLVED', note },
      });
      await navigate();
      notify('Đã giải quyết cảnh báo.', 'success');
      return true;
    }
    if (form.id === 'tv5-alert-evaluate') {
      const { at } = Object.fromEntries(new FormData(form));
      const result = await api('/tv5/alerts/evaluate', {
        method: 'POST', body: { at: at ? `${at}:00+07:00` : null },
      });
      await navigate();
      notify(`Đã đánh giá luật cảnh báo; tạo ${numberText(result.data.created, 0)} cảnh báo mới.`, 'success');
      return true;
    }
    if (form.id === 'tv5-rule-form') {
      const input = Object.fromEntries(new FormData(form));
      const classes = new FormData(form).getAll('classes');
      const body = {
        code: input.code,
        name: input.name,
        source: input.source,
        parameter: input.source === 'SENSOR' ? input.parameter : null,
        condition: input.condition,
        low: input.low === '' ? null : Number(input.low),
        high: input.high === '' ? null : Number(input.high),
        classes: input.condition === 'CLASS_IN' ? classes : null,
        windowMinutes: Number(input.windowMinutes),
        cooldownMinutes: Number(input.cooldownMinutes),
        severity: input.severity,
        category: input.category,
        plotId: input.plotId || null,
        recommendation: input.recommendation || null,
        active: Boolean(input.active),
      };
      const selected = state.selectedRule;
      if (selected?.rule_id) {
        await api(`/tv5/alert-rules/${encodeURIComponent(selected.rule_id)}`, { method: 'PUT', body });
      } else {
        await api('/tv5/alert-rules', { method: 'POST', body });
      }
      state.selectedRule = null;
      await navigate();
      notify('Đã lưu luật cảnh báo.', 'success');
      return true;
    }
    if (form.id === 'tv5-create-report') {
      const values = Object.fromEntries(new FormData(form));
      const body = Object.fromEntries(Object.entries(values).filter(([, value]) => value !== ''));
      if (body.type !== 'TECHNICAL') {
        delete body.from;
        delete body.to;
      }
      const response = await api('/tv5/reports', { method: 'POST', body });
      state.reportPage = 1;
      await navigate();
      notify(response.data.status === 'READY' ? 'Đã tạo báo cáo; tệp có trong lịch sử.' : 'Báo cáo chưa sẵn sàng.', 'success');
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}

export async function handleTv5Action(button, api, navigate, notify) {
  const action = button.dataset.action;
  try {
    if (action === 'tv5-sqi-tab') {
      state.sqiTab = button.dataset.tab;
      await navigate();
      return true;
    }
    if (action === 'tv5-sqi-score') {
      state.scoreId = button.dataset.id;
      await navigate();
      return true;
    }
    if (action === 'tv5-definition-select') {
      state.definitionId = button.dataset.id;
      await navigate();
      return true;
    }
    if (action === 'tv5-sqi-activate') {
      await api(`/tv5/sqi/definitions/${encodeURIComponent(button.dataset.id)}/activate`, {
        method: 'POST', body: {},
      });
      await navigate();
      notify('Đã kích hoạt phiên bản SQI.', 'success');
      return true;
    }
    if (action === 'tv5-add-indicator') {
      const container = document.querySelector('#tv5-indicator-rows');
      if (container && container.children.length < 50) {
        const response = await api('/tv5/sqi/configuration');
        container.insertAdjacentHTML('beforeend', indicatorEditor({}, container.children.length, response.data));
      }
      return true;
    }
    if (action === 'tv5-remove-indicator') {
      button.closest('[data-indicator-row]')?.remove();
      return true;
    }
    if (action === 'tv5-add-class') {
      const container = document.querySelector('#tv5-class-rows');
      if (container && container.children.length < 20) {
        const response = await api('/tv5/sqi/configuration');
        container.insertAdjacentHTML('beforeend', classEditor({}, container.children.length, response.data));
      }
      return true;
    }
    if (action === 'tv5-remove-class') {
      button.closest('[data-class-row]')?.remove();
      return true;
    }
    if (action === 'tv5-alert-tab') {
      state.alertTab = button.dataset.tab;
      state.selectedRule = null;
      await navigate();
      return true;
    }
    if (action === 'tv5-alert-select') {
      state.selectedAlert = button.dataset.id;
      await navigate();
      return true;
    }
    if (action === 'tv5-alert-page') {
      state.alertPage = Number(button.dataset.page);
      state.selectedAlert = '';
      await navigate();
      return true;
    }
    if (action === 'tv5-alert-ack') {
      await api(`/tv5/alerts/${encodeURIComponent(button.dataset.id)}`, {
        method: 'PATCH', body: { status: 'ACK' },
      });
      await navigate();
      notify('Đã xác nhận cảnh báo.', 'success');
      return true;
    }
    if (action === 'tv5-recommendation') {
      await api(`/tv5/recommendations/${encodeURIComponent(button.dataset.id)}`, {
        method: 'PATCH', body: { status: button.dataset.status },
      });
      await navigate();
      notify('Đã cập nhật khuyến nghị.', 'success');
      return true;
    }
    if (action === 'tv5-rule-add') {
      state.selectedRule = {};
      await navigate();
      return true;
    }
    if (action === 'tv5-rule-edit') {
      state.selectedRule = state.ruleRows.find((row) => row.rule_id === button.dataset.id) || {};
      await navigate();
      return true;
    }
    if (action === 'tv5-rule-close') {
      state.selectedRule = null;
      await navigate();
      return true;
    }
    if (action === 'tv5-report-page') {
      state.reportPage = Number(button.dataset.page);
      await navigate();
      return true;
    }
    if (action === 'tv5-report-download') {
      const id = button.dataset.id;
      const format = button.dataset.format.toLowerCase();
      const { data } = await api(`/tv5/reports/${encodeURIComponent(id)}/file`, { responseType: 'blob' });
      const url = URL.createObjectURL(data);
      const link = document.createElement('a');
      link.href = url;
      link.download = `${id}.${format}`;
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      notify('Đã tải báo cáo.', 'success');
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}
