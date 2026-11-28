const viewState = new Map();
const PAGE_SIZE = 50;

const enumOptions = {
  design_type: ['CRD', 'RCBD', 'SPLIT_PLOT', 'FACTORIAL', 'OBSERVATIONAL'],
  status: ['PLANNED', 'RUNNING', 'COMPLETED', 'CANCELLED'],
  sample_type: ['SOIL', 'SOIL_SOLUTION', 'PLANT', 'BIOCHAR'],
  sample_status: ['COLLECTED', 'RECEIVED', 'ANALYZING', 'COMPLETED', 'REJECTED'],
  plot_status: ['ACTIVE', 'FALLOW', 'INACTIVE', 'RETIRED'],
  feedstock_type: ['LITCHI_PRUNING', 'LITCHI_BRANCH', 'LITCHI_LEAF', 'LITCHI_PEEL', 'LITCHI_SEED', 'MIXED', 'OTHER'],
  enrichment_type: ['MICROBIAL', 'NUTRIENT', 'COMPOST', 'MIXED'],
};

const field = (name, label, type = 'text', options = {}) => ({ name, label, type, ...options });
const relation = (name, label, source, options = {}) =>
  field(name, label, 'select', { source, ...options });

const pages = {
  'tv3-farm': {
    title: 'Nông trại & mùa vụ', group: 'Thực nghiệm', permission: 'farm.read', api: 'farm',
    entities: [
      { id: 'sites', title: 'Khu thí nghiệm', key: 'site_id', columns: ['site_code', 'name', 'province', 'district', 'plot_count'],
        fields: [field('site_code', 'Mã khu', 'text', { required: true }), field('name', 'Tên khu', 'text', { required: true }),
          field('province', 'Tỉnh / thành'), field('district', 'Quận / huyện'), field('latitude', 'Vĩ độ', 'number'),
          field('longitude', 'Kinh độ', 'number'), field('elevation_m', 'Cao độ (m)', 'number'), field('climate_zone', 'Vùng khí hậu')] },
      { id: 'plots', title: 'Ô thí nghiệm', key: 'plot_id', columns: ['plot_code', 'site_code', 'area_m2', 'soil_type', 'status', 'current_treatment_code'],
        fields: [relation('site_id', 'Khu thí nghiệm', 'farm/sites', { required: true }), field('plot_code', 'Mã ô', 'text', { required: true }),
          field('area_m2', 'Diện tích (m²)', 'number', { required: true }), field('soil_type', 'Loại đất', 'text', { required: true }),
          field('soil_texture', 'Thành phần cơ giới'), field('latitude', 'Vĩ độ', 'number'), field('longitude', 'Kinh độ', 'number'),
          field('block_no', 'Khối', 'number'), field('status', 'Trạng thái', 'select', { options: enumOptions.plot_status, required: true }),
          field('boundary_geojson', 'Ranh giới GeoJSON', 'json')] },
      { id: 'crops', title: 'Cây trồng', key: 'crop_id', columns: ['crop_code', 'name_vi', 'scientific_name', 'variety'],
        fields: [field('crop_code', 'Mã cây trồng', 'text', { required: true }), field('name_vi', 'Tên tiếng Việt', 'text', { required: true }),
          field('scientific_name', 'Tên khoa học'), field('variety', 'Giống')] },
      { id: 'crop-seasons', title: 'Mùa vụ', key: 'crop_season_id', columns: ['season_code', 'plot_code', 'crop_code', 'crop_name', 'planted_on', 'harvested_on'],
        fields: [relation('plot_id', 'Ô thí nghiệm', 'farm/plots', { required: true }), relation('crop_id', 'Cây trồng', 'farm/crops', { required: true }),
          field('season_code', 'Mã mùa vụ', 'text', { required: true }), field('planted_on', 'Ngày gieo trồng', 'date', { required: true }),
          field('harvested_on', 'Ngày thu hoạch', 'date'), field('planting_density', 'Mật độ trồng', 'number'), field('notes', 'Ghi chú', 'textarea')] },
    ],
  },
  'tv3-experiment': {
    title: 'Thí nghiệm & nghiệm thức', group: 'Thực nghiệm', permission: 'experiment.read', api: 'experiment',
    entities: [
      { id: 'experiments', title: 'Thí nghiệm', key: 'experiment_id', columns: ['experiment_code', 'title', 'site_code', 'design_type', 'started_on', 'status', 'treatment_count', 'plot_count'],
        fields: [relation('site_id', 'Khu thí nghiệm', 'farm/sites', { required: true }), field('experiment_code', 'Mã thí nghiệm', 'text', { required: true }),
          field('title', 'Tên thí nghiệm', 'text', { required: true }), field('design_type', 'Thiết kế', 'select', { options: enumOptions.design_type }),
          field('replicates', 'Số lần lặp', 'number'), field('started_on', 'Ngày bắt đầu', 'date', { required: true }),
          field('ended_on', 'Ngày kết thúc', 'date'), field('principal_investigator', 'ID chủ nhiệm', 'text'),
          field('status', 'Trạng thái', 'select', { options: enumOptions.status }), field('objective', 'Mục tiêu', 'textarea')] },
      { id: 'treatments', title: 'Nghiệm thức', key: 'treatment_id', columns: ['experiment_code', 'treatment_code', 'name', 'biochar_dose_kg_m2', 'biochar_batch_code', 'control_flag'],
        fields: [relation('experiment_id', 'Thí nghiệm', 'experiment/experiments', { required: true }), field('treatment_code', 'Mã nghiệm thức', 'text', { required: true }),
          field('name', 'Tên nghiệm thức', 'text', { required: true }), field('biochar_dose_kg_m2', 'Liều Biochar (kg/m²)', 'number'),
          relation('biochar_batch_id', 'Lô Biochar', 'biochar/batches'), relation('enrichment_batch_id', 'Lô làm giàu', 'biochar/enrichment-batches'),
          field('microbial_formula', 'Công thức vi sinh'), field('fertilizer_desc', 'Mô tả phân bón'),
          field('control_flag', 'Đối chứng', 'checkbox'), field('description', 'Mô tả', 'textarea')] },
      { id: 'treatment-applications', title: 'Áp dụng nghiệm thức', key: 'application_id', columns: ['experiment_code', 'treatment_code', 'plot_code', 'season_code', 'replicate_no', 'applied_on', 'actual_dose_kg_m2'],
        fields: [relation('treatment_id', 'Nghiệm thức', 'experiment/treatments', { required: true }), relation('plot_id', 'Ô thí nghiệm', 'farm/plots', { required: true }),
          relation('crop_season_id', 'Mùa vụ', 'farm/crop-seasons'), field('replicate_no', 'Lần lặp', 'number', { required: true }),
          field('applied_on', 'Ngày áp dụng', 'date', { required: true }), field('effective_from', 'Hiệu lực từ', 'datetime-local', { required: true }),
          field('effective_to', 'Hiệu lực đến', 'datetime-local'), field('actual_dose_kg_m2', 'Liều thực tế (kg/m²)', 'number'),
          field('applied_by', 'ID người áp dụng'), field('notes', 'Ghi chú', 'textarea')] },
      { id: 'growth-stages', title: 'Giai đoạn sinh trưởng', key: 'growth_stage_id', columns: ['crop_id', 'stage_code', 'name_vi', 'stage_order', 'typical_days_from_planting'],
        fields: [relation('crop_id', 'Cây trồng', 'farm/crops', { required: true }), field('stage_code', 'Mã giai đoạn', 'text', { required: true }),
          field('name_vi', 'Tên giai đoạn', 'text', { required: true }), field('stage_order', 'Thứ tự', 'number', { required: true }),
          field('typical_days_from_planting', 'Ngày dự kiến từ khi trồng', 'number')] },
      { id: 'plot-growth-stages', title: 'Giai đoạn thực tế theo ô', key: 'plot_growth_stage_id', columns: ['plot_code', 'season_code', 'stage_code', 'stage_name', 'started_at', 'ended_at'],
        fields: [relation('crop_season_id', 'Mùa vụ', 'farm/crop-seasons', { required: true }),
          relation('growth_stage_id', 'Giai đoạn', 'experiment/growth-stages', { required: true }),
          field('started_at', 'Bắt đầu', 'datetime-local', { required: true }), field('ended_at', 'Kết thúc', 'datetime-local'),
          field('observed_by', 'ID người ghi nhận')] },
    ],
  },
  'tv3-biochar': {
    title: 'Biochar & truy xuất nguồn gốc', group: 'Thực nghiệm', permission: 'biochar.read', api: 'biochar',
    entities: [
      { id: 'feedstock-batches', title: 'Lô phụ phẩm', key: 'feedstock_batch_id', columns: ['batch_code', 'feedstock_type', 'source_location', 'collected_on', 'mass_kg', 'input_mass_kg_total'],
        fields: [field('batch_code', 'Mã lô', 'text', { required: true }), field('feedstock_type', 'Loại phụ phẩm', 'select', { options: enumOptions.feedstock_type, required: true }),
          field('source_location', 'Nguồn thu gom'), field('collected_on', 'Ngày thu gom', 'date', { required: true }),
          field('mass_kg', 'Khối lượng (kg)', 'number', { required: true }), field('moisture_pct', 'Độ ẩm (%)', 'number'),
          field('pretreatment', 'Tiền xử lý', 'textarea'), field('notes', 'Ghi chú', 'textarea')] },
      { id: 'batches', title: 'Lô Biochar', key: 'biochar_batch_id', columns: ['batch_code', 'feedstock_batch_code', 'produced_on', 'reactor_type', 'input_mass_kg', 'output_mass_kg', 'yield_pct', 'safety_status'],
        fields: [field('batch_code', 'Mã lô', 'text', { required: true }), relation('feedstock_batch_id', 'Lô phụ phẩm', 'biochar/feedstock-batches', { required: true }),
          field('produced_on', 'Ngày sản xuất', 'date', { required: true }), field('reactor_type', 'Loại lò phản ứng'),
          field('pyrolysis_temp_c', 'Nhiệt độ nhiệt phân (°C)', 'number'), field('residence_time_min', 'Thời gian lưu (phút)', 'number'),
          field('heating_rate_c_min', 'Tốc độ gia nhiệt (°C/phút)', 'number'), field('input_mass_kg', 'Khối lượng đầu vào (kg)', 'number'),
          field('output_mass_kg', 'Khối lượng đầu ra (kg)', 'number'), field('ph', 'pH', 'number'), field('ec_ds_m', 'EC (dS/m)', 'number'),
          field('carbon_pct', 'Carbon (%)', 'number'), field('ash_pct', 'Tro (%)', 'number'),
          field('surface_area_m2_g', 'Diện tích bề mặt (m²/g)', 'number'), field('cec_cmol_kg', 'CEC (cmol/kg)', 'number'),
          field('heavy_metals_mg_kg', 'Kim loại nặng (JSON)', 'json'), field('notes', 'Ghi chú', 'textarea')] },
      { id: 'enrichment-batches', title: 'Lô làm giàu', key: 'enrichment_batch_id', columns: ['batch_code', 'biochar_batch_code', 'enrichment_type', 'started_on', 'finished_on', 'incubation_days'],
        fields: [field('batch_code', 'Mã lô', 'text', { required: true }), relation('biochar_batch_id', 'Lô Biochar', 'biochar/batches', { required: true }),
          field('enrichment_type', 'Loại làm giàu', 'select', { options: enumOptions.enrichment_type, required: true }),
          field('microbial_formula', 'Công thức vi sinh', 'textarea'), field('nutrient_formula', 'Công thức dinh dưỡng', 'textarea'),
          field('ratio_desc', 'Tỷ lệ phối trộn'), field('started_on', 'Ngày bắt đầu', 'date', { required: true }),
          field('finished_on', 'Ngày hoàn thành', 'date'), field('notes', 'Ghi chú', 'textarea')] },
      { id: 'enrichment-results', title: 'Kết quả làm giàu', key: 'enrichment_result_id', columns: ['batch_code', 'parameter_code', 'value', 'unit', 'measured_on', 'method', 'pass_flag'],
        fields: [relation('enrichment_batch_id', 'Lô làm giàu', 'biochar/enrichment-batches', { required: true }),
          relation('parameter_code', 'Chỉ tiêu', 'ref/parameters', { required: true, optionValue: 'parameter_code', optionLabel: 'parameter_code' }),
          field('value', 'Giá trị', 'number', { required: true }), field('unit', 'Đơn vị', 'text', { required: true }),
          field('measured_on', 'Ngày đo', 'date', { required: true }), field('method', 'Phương pháp'),
          field('pass_flag', 'Đạt', 'checkbox')] },
    ],
  },
  'tv3-laboratory': {
    title: 'Phòng thí nghiệm', group: 'Thực nghiệm', permission: 'laboratory.read', api: 'laboratory',
    entities: [
      { id: 'methods', title: 'Phương pháp', key: 'method_id', columns: ['method_code', 'parameter_code', 'parameter_name', 'name', 'unit', 'detection_limit'],
        fields: [field('method_code', 'Mã phương pháp', 'text', { required: true }), relation('parameter_code', 'Chỉ tiêu', 'ref/parameters', { required: true, optionValue: 'parameter_code', optionLabel: 'parameter_code' }),
          field('name', 'Tên phương pháp', 'text', { required: true }), field('standard_ref', 'Tiêu chuẩn tham chiếu'),
          field('instrument', 'Thiết bị'), field('detection_limit', 'Giới hạn phát hiện', 'number'),
          field('quantification_limit', 'Giới hạn định lượng', 'number'), field('unit', 'Đơn vị', 'text', { required: true })] },
      { id: 'samples', title: 'Mẫu', key: 'sample_id', columns: ['sample_code', 'plot_code', 'sample_type', 'sampled_at', 'depth_from_cm', 'depth_to_cm', 'status', 'draft_count', 'approved_count'],
        fields: [field('sample_code', 'Mã mẫu', 'text', { required: true }), relation('plot_id', 'Ô thí nghiệm', 'farm/plots', { required: true }),
          field('sample_type', 'Loại mẫu', 'select', { options: enumOptions.sample_type, required: true }),
          field('sampled_at', 'Thời điểm lấy mẫu', 'datetime-local', { required: true }), field('depth_from_cm', 'Độ sâu từ (cm)', 'number'),
          field('depth_to_cm', 'Độ sâu đến (cm)', 'number'), field('latitude', 'Vĩ độ', 'number'), field('longitude', 'Kinh độ', 'number'),
          field('near_node_id', 'ID node gần nhất'), field('composite_of', 'Số mẫu gộp', 'number'),
          field('received_at', 'Thời điểm tiếp nhận', 'datetime-local'),
          field('status', 'Trạng thái', 'select', { options: enumOptions.sample_status }), field('notes', 'Ghi chú', 'textarea')] },
      { id: 'results', title: 'Kết quả phân tích', key: 'lab_result_id', columns: ['sample_code', 'plot_code', 'parameter_code', 'parameter_name', 'value', 'unit', 'method_code', 'replicate_no', 'result_status'],
        fields: [relation('sample_id', 'Mẫu', 'laboratory/samples', { required: true, optionValue: 'sample_id', optionLabel: 'sample_code' }),
          relation('parameter_code', 'Chỉ tiêu', 'ref/parameters', { required: true, optionValue: 'parameter_code', optionLabel: 'parameter_code' }),
          field('value', 'Giá trị', 'number', { required: true }), field('unit', 'Đơn vị'),
          relation('method_id', 'Phương pháp', 'laboratory/methods', { optionValue: 'method_id', optionLabel: 'method_code' }),
          field('replicate_no', 'Lần lặp', 'number', { required: true }), field('analyzed_at', 'Thời điểm phân tích', 'datetime-local')] },
    ],
    extra: ['sensor-vs-lab', 'import'],
  },
};

export const tv3Pages = Object.entries(pages).map(([id, page]) => ({
  id, title: page.title, permission: page.permission, group: page.group, icon: '▦',
}));

const html = (value) => String(value ?? '').replace(/[&<>"']/g, (character) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
})[character]);

function stateFor(pageId) {
  if (!viewState.has(pageId)) {
    const config = pages[pageId];
    viewState.set(pageId, { resource: config.entities[0].id, page: 1, editId: null, detail: null, filters: {}, importResult: null });
  }
  return viewState.get(pageId);
}

function entityFor(config, resource) {
  return config.entities.find((entity) => entity.id === resource);
}

function rowLabel(row, valueField, labelField) {
  const value = row[valueField];
  if (labelField && row[labelField] != null) return `${row[labelField]} · ${value}`;
  const label = row.plot_code || row.site_code || row.experiment_code || row.treatment_code
    || row.batch_code || row.sample_code || row.name_vi || row.name || row.title || value;
  return `${label} · ${value}`;
}

async function loadOptions(entity, api) {
  const sources = [...new Set(entity.fields.map((item) => item.source).filter(Boolean))];
  const entries = await Promise.all(sources.map(async (source) => {
    const [root, resource] = source.split('/');
    const path = source === 'ref/parameters'
      ? '/ref/parameters'
      : `/${root}/${resource}?page=1&limit=100`;
    const { data } = await api(path);
    return [source, Array.isArray(data) ? data : data?.devices || []];
  }));
  return Object.fromEntries(entries);
}

function fieldValue(item, row) {
  const value = row?.[item.name];
  if (value == null) return '';
  if (item.type === 'datetime-local') {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? '' : new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  }
  if (item.type === 'json' && typeof value === 'string') {
    try { return JSON.stringify(JSON.parse(value), null, 2); } catch { return value; }
  }
  return String(value);
}

function renderField(item, row, options) {
  const value = fieldValue(item, row);
  const required = item.required ? 'required' : '';
  const name = html(item.name);
  let control;
  if (item.type === 'select') {
    const selectOptions = item.options || (item.source
      ? (options[item.source] || []).map((option) => {
        const valueField = item.optionValue || Object.keys(option).find((key) => key.endsWith('_id'))
          || 'parameter_code';
        return {
          value: option[valueField],
          label: rowLabel(option, valueField, item.optionLabel),
        };
      })
      : []);
    const choices = selectOptions.map((option) => {
      const optionValue = typeof option === 'string' ? option : option.value;
      const optionLabel = typeof option === 'string' ? option : option.label;
      return `<option value="${html(optionValue)}" ${String(optionValue) === value ? 'selected' : ''}>${html(optionLabel)}</option>`;
    }).join('');
    control = `<select name="${name}" ${required}><option value="">${item.required ? 'Chọn…' : 'Không chọn'}</option>${choices}
      ${value && !selectOptions.some((option) => String(typeof option === 'string' ? option : option.value) === value)
        ? `<option value="${html(value)}" selected>${html(value)}</option>` : ''}</select>`;
  } else if (item.type === 'textarea' || item.type === 'json') {
    control = `<textarea name="${name}" ${required} ${item.type === 'json' ? 'spellcheck="false"' : ''}>${html(value)}</textarea>`;
  } else if (item.type === 'checkbox') {
    control = `<input type="checkbox" name="${name}" value="true" ${value === 'true' ? 'checked' : ''}>`;
  } else {
    const numeric = item.type === 'number' ? 'step="any"' : '';
    control = `<input name="${name}" type="${item.type}" ${numeric} value="${html(value)}" ${required}>`;
  }
  return `<label class="field"><span class="field-label">${html(item.label)}${item.required ? ' *' : ''}</span>${control}</label>`;
}

async function renderEditor(config, entity, api, editId) {
  const options = await loadOptions(entity, api);
  let row = null;
  if (editId) {
    const { data } = await api(`/${config.api}/${entity.id}/${encodeURIComponent(editId)}`);
    row = data;
  }
  return `<details class="card tv3-editor" ${editId ? 'open' : ''}>
    <summary><strong>${editId ? 'Chỉnh sửa' : 'Thêm mới'} · ${html(entity.title)}</strong></summary>
    <form id="tv3-editor-form" data-tv3-resource="${html(entity.id)}" data-tv3-id="${html(editId || '')}" class="form grid-3">
      ${entity.fields.map((item) => renderField(item, row, options)).join('')}
      <div class="tv3-form-actions">
        <button class="btn btn-primary" type="submit">${editId ? 'Lưu thay đổi' : 'Tạo mới'}</button>
        ${editId ? '<button class="btn" type="button" data-action="tv3-cancel-edit">Hủy</button>' : ''}
      </div>
    </form>
  </details>`;
}

function cellValue(value) {
  if (value == null || value === '') return '—';
  if (typeof value === 'boolean') return value ? 'Có' : 'Không';
  if (typeof value === 'object') return html(JSON.stringify(value));
  const text = String(value);
  return html(text.length > 120 ? `${text.slice(0, 117)}…` : text);
}

function resultActionButtons(row, user) {
  const buttons = [];
  if (row.result_status === 'DRAFT' && user.permissions.includes('laboratory.write')) {
    buttons.push(`<button class="btn btn-sm" data-action="tv3-result-action" data-kind="verify" data-id="${html(row.lab_result_id)}">Xác minh</button>`);
  }
  if (row.result_status === 'VERIFIED' && user.permissions.includes('laboratory.approve')) {
    buttons.push(`<button class="btn btn-sm btn-primary" data-action="tv3-result-action" data-kind="approve" data-id="${html(row.lab_result_id)}">Duyệt</button>`);
  }
  if (['DRAFT', 'VERIFIED'].includes(row.result_status) && user.permissions.includes('laboratory.approve')) {
    buttons.push(`<button class="btn btn-sm btn-danger" data-action="tv3-result-action" data-kind="reject" data-id="${html(row.lab_result_id)}">Từ chối</button>`);
  }
  return buttons.join('');
}

function renderRows(config, entity, rows, user) {
  const canWrite = user.permissions.includes(`${config.api}.write`);
  const hasResultsWorkflow = config.api === 'laboratory' && entity.id === 'results';
  const head = entity.columns.map((column) => `<th>${html(column.replaceAll('_', ' '))}</th>`).join('');
  const dataRows = rows.map((row) => {
    const checkbox = hasResultsWorkflow ? `<td><input class="tv3-result-check" type="checkbox" value="${html(row.lab_result_id)}" aria-label="Chọn kết quả ${html(row.sample_code)}"></td>` : '';
    const values = entity.columns.map((column) => `<td>${cellValue(row[column])}</td>`).join('');
    const actions = [];
    if (canWrite && (!hasResultsWorkflow || row.result_status === 'DRAFT')) {
      actions.push(`<button class="btn btn-sm" data-action="tv3-edit" data-id="${html(row[entity.key])}">Sửa</button>`);
      actions.push(`<button class="btn btn-sm btn-danger" data-action="tv3-delete" data-id="${html(row[entity.key])}">Xóa</button>`);
    }
    if (config.api === 'experiment' && entity.id === 'experiments') {
      actions.push(`<button class="btn btn-sm" data-action="tv3-summary" data-id="${html(row[entity.key])}">Tóm tắt</button>`);
    }
    if (config.api === 'biochar' && ['batches', 'enrichment-batches'].includes(entity.id)) {
      actions.push(`<button class="btn btn-sm" data-action="tv3-trace" data-resource="${html(entity.id)}" data-id="${html(row[entity.key])}">Truy xuất</button>`);
    }
    if (hasResultsWorkflow) actions.push(resultActionButtons(row, user));
    const actionCell = actions.filter(Boolean).join(' ');
    return `<tr>${checkbox}${values}<td><div class="row-actions">${actionCell || '—'}</div></td></tr>`;
  }).join('');
  return `<div class="table-wrap"><table class="table"><thead><tr>${hasResultsWorkflow ? '<th></th>' : ''}${head}<th>Thao tác</th></tr></thead>
    <tbody>${dataRows || `<tr><td class="empty" colspan="${entity.columns.length + (hasResultsWorkflow ? 2 : 1)}">Chưa có dữ liệu.</td></tr>`}</tbody></table></div>`;
}

function renderPager(meta, page) {
  const total = meta?.total ?? 0;
  const last = Math.max(1, Math.ceil(total / PAGE_SIZE));
  return `<div class="pager"><span class="small muted">${total} bản ghi · trang ${page}/${last}</span><div class="row-actions">
    <button class="btn btn-sm" data-action="tv3-page" data-page="${Math.max(1, page - 1)}" ${page <= 1 ? 'disabled' : ''}>Trước</button>
    <button class="btn btn-sm" data-action="tv3-page" data-page="${Math.min(last, page + 1)}" ${page >= last ? 'disabled' : ''}>Tiếp</button>
  </div></div>`;
}

function renderImportReport(report) {
  if (!report) return '';
  const errors = report.errors?.length
    ? `<div class="table-wrap"><table class="table"><thead><tr><th>Dòng</th><th>Trường</th><th>Lỗi</th></tr></thead><tbody>
      ${report.errors.map((item) => `<tr><td>${html(item.line)}</td><td>${html(item.field)}</td><td>${html(item.message)}</td></tr>`).join('')}
    </tbody></table></div>`
    : '<p class="alert alert-ok">Không có lỗi dữ liệu.</p>';
  return `<article class="card"><h2 class="card-head">Kết quả ${report.inserted ? 'nhập dữ liệu' : 'kiểm tra'}</h2>
    <p>${report.valid}/${report.total} dòng hợp lệ · ${report.inserted} dòng đã ghi vào hệ thống.</p>${errors}</article>`;
}

function renderLaboratoryTabs(state) {
  const config = pages['tv3-laboratory'];
  const tabs = config.entities.map((item) => `<button class="tab ${item.id === state.resource ? 'active' : ''}" data-action="tv3-resource" data-resource="${html(item.id)}">${html(item.title)}</button>`).join('');
  const extras = config.extra.map((item) => `<button class="tab ${item === state.resource ? 'active' : ''}" data-action="tv3-resource" data-resource="${html(item)}">${item === 'import' ? 'Nhập Excel' : 'Sensor vs Lab'}</button>`).join('');
  return `<div class="tabs tv3-tabs">${tabs}${extras}</div>`;
}

async function renderImport(api, state) {
  return `<div class="page-header"><div><h1>Nhập kết quả Excel</h1><p class="muted">Tải mẫu, kiểm tra trước, sau đó bỏ chọn chế độ thử để ghi dữ liệu. Tối đa 2.000 dòng, 1,4 MB.</p></div>
    <div class="page-actions"><button class="btn" data-action="tv3-download-template">Tải mẫu Excel</button></div></div>
    <article class="card"><form id="tv3-import-form" class="form grid-2">
      <label class="field"><span class="field-label">Tệp .xlsx</span><input type="file" name="file" accept=".xlsx" required></label>
      <label class="field"><span class="field-label"><input type="checkbox" name="dry_run" checked> Chỉ kiểm tra (không ghi dữ liệu)</span>
        <span class="small muted">Bỏ chọn chỉ sau khi kết quả kiểm tra không có lỗi.</span></label>
      <div><button class="btn btn-primary" type="submit">Kiểm tra / nhập</button></div>
    </form></article>
    ${renderImportReport(state.importResult)}`;
}

async function renderSensorComparison(api, state) {
  const filter = state.filters;
  const query = new URLSearchParams();
  for (const name of ['plot_code', 'parameter_code']) if (filter[name]) query.set(name, filter[name]);
  for (const name of ['from', 'to']) if (filter[name]) query.set(name, new Date(filter[name]).toISOString());
  const queryString = query.toString();
  const [{ data: result }, { data: plots }, { data: parameters }] = await Promise.all([
    api(`/laboratory/sensor-vs-lab${queryString ? `?${queryString}` : ''}`),
    api('/farm/plots?page=1&limit=100'),
    api('/ref/parameters'),
  ]);
  const plotOptions = plots.map((plot) => `<option value="${html(plot.plot_code)}" ${plot.plot_code === filter.plot_code ? 'selected' : ''}>${html(plot.plot_code)}</option>`).join('');
  const parameterOptions = parameters.map((item) => `<option value="${html(item.parameter_code)}" ${item.parameter_code === filter.parameter_code ? 'selected' : ''}>${html(item.parameter_code)} · ${html(item.name_vi)}</option>`).join('');
  const rows = result.items.map((item) => {
    const outlier = item.diff_pct != null && Math.abs(Number(item.diff_pct)) > 15;
    return `<tr class="${outlier ? 'tv3-outlier' : ''}"><td>${html(item.plot_code)}</td><td>${html(item.sample_code)}</td>
      <td>${html(item.parameter_code)}</td><td>${cellValue(item.lab_value)}</td><td>${cellValue(item.sensor_value)}</td>
      <td>${cellValue(item.diff)}</td><td>${item.diff_pct == null ? '—' : `${cellValue(item.diff_pct)}%`}</td><td>${cellValue(item.n_readings)}</td></tr>`;
  }).join('');
  const summaries = result.summary.map((item) => `<tr><td>${html(item.parameter_code)}</td><td>${cellValue(item.comparisons)}</td>
    <td>${cellValue(item.sensor_matches)}</td><td>${item.average_absolute_diff_pct == null ? '—' : `${cellValue(item.average_absolute_diff_pct)}%`}</td>
    <td>${item.maximum_absolute_diff_pct == null ? '—' : `${cellValue(item.maximum_absolute_diff_pct)}%`}</td></tr>`).join('');
  return `<div class="page-header"><div><h1>Đối chiếu cảm biến – phòng thí nghiệm</h1><p class="muted">Sensor trung bình trong ±2 giờ quanh thời điểm lấy mẫu. Sai lệch tuyệt đối trên 15% được tô đỏ.</p></div></div>
    <form id="tv3-sensor-filter" class="toolbar card">
      <label class="field"><span class="field-label">Ô thí nghiệm</span><select name="plot_code"><option value="">Tất cả</option>${plotOptions}</select></label>
      <label class="field"><span class="field-label">Chỉ tiêu</span><select name="parameter_code"><option value="">Tất cả</option>${parameterOptions}</select></label>
      <label class="field"><span class="field-label">Từ</span><input name="from" type="datetime-local" value="${html(filter.from || '')}"></label>
      <label class="field"><span class="field-label">Đến</span><input name="to" type="datetime-local" value="${html(filter.to || '')}"></label>
      <button class="btn btn-primary" type="submit">Lọc</button>
    </form>
    <article class="card"><h2 class="card-head">Tổng hợp theo chỉ tiêu</h2><div class="table-wrap"><table class="table">
      <thead><tr><th>Chỉ tiêu</th><th>So sánh</th><th>Có sensor</th><th>Sai lệch TB tuyệt đối</th><th>Sai lệch lớn nhất</th></tr></thead>
      <tbody>${summaries || '<tr><td class="empty" colspan="5">Chưa có cặp dữ liệu để đối chiếu.</td></tr>'}</tbody></table></div></article>
    <article class="card"><h2 class="card-head">Chi tiết so sánh</h2><div class="table-wrap"><table class="table">
      <thead><tr><th>Ô</th><th>Mẫu</th><th>Chỉ tiêu</th><th>Phòng lab</th><th>Cảm biến</th><th>Chênh lệch</th><th>%</th><th>Số lần đo</th></tr></thead>
      <tbody>${rows || '<tr><td class="empty" colspan="8">Không có kết quả phù hợp.</td></tr>'}</tbody></table></div></article>`;
}

export async function renderTv3Page(pageId, api, user) {
  const config = pages[pageId];
  if (!config) return '<div class="card">Không tìm thấy trang TV3.</div>';
  const state = stateFor(pageId);
  if (config.api === 'laboratory' && state.resource === 'sensor-vs-lab') {
    return `<div class="tv3-page"><div id="notice" hidden></div>${renderLaboratoryTabs(state)}${await renderSensorComparison(api, state)}</div>`;
  }
  if (config.api === 'laboratory' && state.resource === 'import') {
    return `<div class="tv3-page"><div id="notice" hidden></div>${renderLaboratoryTabs(state)}${await renderImport(api, state)}</div>`;
  }
  const entity = entityFor(config, state.resource) || config.entities[0];
  state.resource = entity.id;
  const query = new URLSearchParams({ page: String(state.page), limit: String(PAGE_SIZE) });
  const { data: rows, meta } = await api(`/${config.api}/${entity.id}?${query}`);
  const editor = user.permissions.includes(`${config.api}.write`)
    ? await renderEditor(config, entity, api, state.editId)
    : '';
  const tabs = config.api === 'laboratory'
    ? renderLaboratoryTabs(state)
    : `<div class="tabs tv3-tabs">${config.entities.map((item) =>
      `<button class="tab ${item.id === entity.id ? 'active' : ''}" data-action="tv3-resource" data-resource="${html(item.id)}">${html(item.title)}</button>`).join('')}</div>`;
  const detail = state.detail ? `<article class="card"><div class="card-head"><h2>Chi tiết truy xuất / tóm tắt</h2>
    <button class="btn btn-sm" data-action="tv3-close-detail">Đóng</button></div><pre class="json">${html(JSON.stringify(state.detail, null, 2))}</pre></article>` : '';
  const bulk = config.api === 'laboratory' && entity.id === 'results' && user.permissions.some((permission) => ['laboratory.write', 'laboratory.approve'].includes(permission))
    ? `<div class="toolbar"><strong>Thao tác hàng loạt:</strong>
      ${user.permissions.includes('laboratory.write') ? '<button class="btn btn-sm" data-action="tv3-bulk" data-kind="verify">Xác minh đã chọn</button>' : ''}
      ${user.permissions.includes('laboratory.approve') ? '<button class="btn btn-sm btn-primary" data-action="tv3-bulk" data-kind="approve">Duyệt đã chọn</button><button class="btn btn-sm btn-danger" data-action="tv3-bulk" data-kind="reject">Từ chối đã chọn</button>' : ''}
    </div>` : '';
  return `<div class="tv3-page"><div id="notice" hidden></div><div class="page-header"><div><h1>${html(config.title)}</h1>
      <p class="muted">${meta?.total ?? rows.length} bản ghi · thao tác được giới hạn theo quyền tài khoản.</p></div>
      <div class="page-actions"><button class="btn" data-action="refresh-page">Làm mới</button></div></div>
    ${tabs}${detail}${editor}
    <article class="card"><div class="card-head"><h2>${html(entity.title)}</h2></div>${bulk}
      ${renderRows(config, entity, rows, user)}${renderPager(meta, state.page)}</article></div>`;
}

function toInputDateTime(value) {
  return value ? new Date(value).toISOString() : null;
}

function collectEditorData(form, entity) {
  const body = {};
  for (const item of entity.fields) {
    const control = form.elements.namedItem(item.name);
    if (item.type === 'checkbox') {
      body[item.name] = control.checked;
      continue;
    }
    const value = control.value.trim();
    if (!value) {
      if (item.required) throw new Error(`${item.label}: trường bắt buộc.`);
      if (item.nullable) body[item.name] = null;
      continue;
    }
    if (item.type === 'number') {
      const number = Number(value);
      if (!Number.isFinite(number)) throw new Error(`${item.label}: giá trị số không hợp lệ.`);
      body[item.name] = number;
    } else if (item.type === 'json') {
      try { body[item.name] = JSON.parse(value); } catch { throw new Error(`${item.label}: JSON không hợp lệ.`); }
    } else if (item.type === 'datetime-local') {
      body[item.name] = toInputDateTime(value);
    } else {
      body[item.name] = value;
    }
  }
  return body;
}

export async function handleTv3Submit(form, api, navigate, notify) {
  const pageId = form.closest('.content')?.querySelector('[data-tv3-page]')?.dataset.tv3Page;
  const activePage = [...viewState.keys()].find((id) => document.querySelector(`[data-page="${id}"].active`)) || pageId;
  const config = pages[activePage];
  if (!config) return false;
  const state = stateFor(activePage);
  try {
    if (form.id === 'tv3-editor-form') {
      const entity = entityFor(config, form.dataset.tv3Resource);
      const body = collectEditorData(form, entity);
      const id = form.dataset.tv3Id;
      await api(`/${config.api}/${entity.id}${id ? `/${encodeURIComponent(id)}` : ''}`, {
        method: id ? 'PATCH' : 'POST', body,
      });
      state.editId = null;
      await navigate();
      notify(id ? 'Đã cập nhật bản ghi.' : 'Đã tạo bản ghi.', 'success');
      return true;
    }
    if (form.id === 'tv3-sensor-filter') {
      const values = Object.fromEntries(new FormData(form).entries());
      state.filters = { ...values };
      await navigate();
      return true;
    }
    if (form.id === 'tv3-import-form') {
      const file = form.elements.namedItem('file').files[0];
      if (!file) throw new Error('Chọn tệp Excel trước khi tiếp tục.');
      if (file.size > 1_400_000) throw new Error('Tệp vượt quá giới hạn 1,4 MB.');
      const fileBase64 = await new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onerror = () => reject(new Error('Không thể đọc tệp Excel.'));
        reader.onload = () => resolve(String(reader.result).split(',')[1]);
        reader.readAsDataURL(file);
      });
      const dryRun = form.elements.namedItem('dry_run').checked;
      const { data } = await api('/laboratory/results/import', {
        method: 'POST', body: { file_base64: fileBase64, dry_run: dryRun },
      });
      state.importResult = data;
      await navigate();
      notify(dryRun ? 'Đã kiểm tra tệp; chưa ghi dữ liệu.' : 'Đã xử lý yêu cầu nhập Excel.', data.errors?.length ? 'error' : 'success');
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}

export async function handleTv3Action(button, api, navigate, notify) {
  const pageId = [...viewState.keys()].find((id) => document.querySelector(`[data-page="${id}"].active`));
  const config = pages[pageId];
  if (!config) return false;
  const state = stateFor(pageId);
  const action = button.dataset.action;
  try {
    if (action === 'tv3-resource') {
      state.resource = button.dataset.resource;
      state.page = 1;
      state.editId = null;
      state.detail = null;
      await navigate();
      return true;
    }
    if (action === 'tv3-page') {
      state.page = Number(button.dataset.page);
      await navigate();
      return true;
    }
    if (action === 'tv3-edit') {
      state.editId = button.dataset.id;
      await navigate();
      return true;
    }
    if (action === 'tv3-cancel-edit') {
      state.editId = null;
      await navigate();
      return true;
    }
    if (action === 'tv3-delete') {
      if (!window.confirm('Xóa bản ghi này? Thao tác có thể bị từ chối nếu bản ghi đang được tham chiếu.')) return true;
      const entity = entityFor(config, state.resource);
      await api(`/${config.api}/${entity.id}/${encodeURIComponent(button.dataset.id)}`, { method: 'DELETE' });
      await navigate();
      notify('Đã xóa bản ghi.', 'success');
      return true;
    }
    if (action === 'tv3-summary') {
      const { data } = await api(`/experiment/experiments/${encodeURIComponent(button.dataset.id)}/summary`);
      state.detail = data;
      await navigate();
      return true;
    }
    if (action === 'tv3-trace') {
      const resource = button.dataset.resource === 'batches' ? 'batches' : 'enrichment-batches';
      const { data } = await api(`/biochar/${resource}/${encodeURIComponent(button.dataset.id)}/trace`);
      state.detail = data;
      await navigate();
      return true;
    }
    if (action === 'tv3-close-detail') {
      state.detail = null;
      await navigate();
      return true;
    }
    if (action === 'tv3-result-action') {
      const kind = button.dataset.kind;
      const reason = kind === 'reject' ? window.prompt('Nhập lý do từ chối:') : null;
      if (kind === 'reject' && !reason?.trim()) return true;
      await api(`/laboratory/results/${encodeURIComponent(button.dataset.id)}/${kind}`, {
        method: 'POST', ...(kind === 'reject' ? { body: { reason: reason.trim() } } : {}),
      });
      await navigate();
      notify(kind === 'reject' ? 'Đã từ chối kết quả.' : `Đã ${kind === 'verify' ? 'xác minh' : 'duyệt'} kết quả.`, 'success');
      return true;
    }
    if (action === 'tv3-bulk') {
      const ids = [...document.querySelectorAll('.tv3-result-check:checked')].map((input) => input.value);
      if (!ids.length) {
        notify('Chọn ít nhất một kết quả.');
        return true;
      }
      const kind = button.dataset.kind;
      const reason = kind === 'reject' ? window.prompt('Nhập lý do từ chối các kết quả đã chọn:') : null;
      if (kind === 'reject' && !reason?.trim()) return true;
      await api(`/laboratory/results/bulk/${kind}`, {
        method: 'POST', body: { ids, ...(kind === 'reject' ? { reason: reason.trim() } : {}) },
      });
      await navigate();
      notify(`Đã xử lý ${ids.length} kết quả.`, 'success');
      return true;
    }
    if (action === 'tv3-download-template') {
      const { data } = await api('/laboratory/results/import-template', { responseType: 'blob' });
      const url = URL.createObjectURL(data);
      const link = document.createElement('a');
      link.href = url;
      link.download = 'lab-results-template.xlsx';
      document.body.append(link);
      link.click();
      link.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      return true;
    }
  } catch (error) {
    notify(error.message);
    return true;
  }
  return false;
}
