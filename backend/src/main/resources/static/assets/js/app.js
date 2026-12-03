import { handleTv3Action, handleTv3Submit, renderTv3Page, tv3Pages } from './tv3.js';
import { handleTv4Action, handleTv4Submit, renderTv4Page, tv4Pages } from './tv4.js';
import { handleTv5Action, handleTv5Submit, renderTv5Page, tv5Pages } from './tv5.js';
import { handleTv6Action, handleTv6Submit, renderTv6Page, tv6Pages } from './tv6.js';

const API_ROOT = '/api/v1';
const TOKEN_KEY = 'aiot.accessToken';
const REFRESH_KEY = 'aiot.refreshToken';

const state = {
  accessToken: sessionStorage.getItem(TOKEN_KEY),
  refreshToken: sessionStorage.getItem(REFRESH_KEY),
  user: null,
  page: 'dashboard',
  roleId: null,
  userQuery: '',
  userActive: '',
  userRole: '',
  userPage: 1,
  editingUserId: null,
  editingOrganizationId: null,
  generatedKey: null,
  resetPassword: null,
  renderId: 0,
  deviceMapPoints: { gateways: [], nodes: [] },
  deviceMap: null,
  readingFilters: { node_id: '', sensor_id: '', plot_id: '', from: '', to: '', limit: '100' },
};

const root = document.querySelector('#root');
const escapeHtml = (value) => String(value ?? '').replace(/[&<>"']/g, (character) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
})[character]);
const dateText = (value) => value ? new Date(value).toLocaleString('vi-VN') : '—';
const numberText = (value, digits = 2) => value == null ? '—' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: digits });

const pages = [
  { id: 'dashboard', title: 'Tổng quan', permission: 'reporting.read', group: 'Tổng quan', icon: '◫' },
  { id: 'devices', title: 'Bản đồ thiết bị', permission: 'iot.read', group: 'IoT', icon: '⌖' },
  { id: 'monitoring', title: 'Giám sát cảm biến', permission: 'iot.read', group: 'IoT', icon: '⌁' },
  ...tv3Pages,
  ...tv4Pages,
  ...tv5Pages,
  ...tv6Pages,
  { id: 'users', title: 'Người dùng', permission: 'iam.read', group: 'Quản trị', icon: '♙' },
  { id: 'organizations', title: 'Tổ chức', permission: 'iam.read', group: 'Quản trị', icon: '▣' },
  { id: 'roles', title: 'Vai trò & quyền', permission: 'iam.read', group: 'Quản trị', icon: '◇' },
  { id: 'api-keys', title: 'API keys', permission: 'iam.read', group: 'Quản trị', icon: '⌘' },
  { id: 'audit', title: 'Nhật ký', permission: 'audit.read', group: 'Quản trị', icon: '≡' },
  { id: 'ref', title: 'Danh mục chỉ tiêu', permission: null, group: 'Dữ liệu', icon: '▦' },
  { id: 'system', title: 'Trạng thái hệ thống', permission: 'iam.read', group: 'Hệ thống', icon: '⚙' },
  { id: 'account', title: 'Tài khoản của tôi', permission: null, group: 'Cá nhân', icon: '●' },
];

function clearSession() {
  state.accessToken = null;
  state.refreshToken = null;
  state.user = null;
  state.generatedKey = null;
  state.resetPassword = null;
  state.editingUserId = null;
  state.editingOrganizationId = null;
  sessionStorage.removeItem(TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_KEY);
}

function setSession(data) {
  state.accessToken = data.accessToken;
  state.refreshToken = data.refreshToken || state.refreshToken;
  state.user = data.user;
  sessionStorage.setItem(TOKEN_KEY, state.accessToken);
  if (state.refreshToken) sessionStorage.setItem(REFRESH_KEY, state.refreshToken);
}

async function api(path, options = {}, mayRefresh = true) {
  const headers = new Headers(options.headers || {});
  headers.set('Accept', options.responseType === 'blob' ? '*/*' : 'application/json');
  if (options.body !== undefined) headers.set('Content-Type', 'application/json');
  if (state.accessToken && !options.public) headers.set('Authorization', `Bearer ${state.accessToken}`);

  const response = await fetch(`${API_ROOT}${path}`, {
    method: options.method || 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  const result = options.responseType === 'blob'
    ? await response.blob()
    : await response.text().then((text) => text ? JSON.parse(text) : null);

  if (response.status === 401 && mayRefresh && state.refreshToken
      && path !== '/auth/login' && path !== '/auth/refresh') {
    try {
      const refreshed = await api('/auth/refresh', {
        method: 'POST', body: { refreshToken: state.refreshToken }, public: true,
      }, false);
      state.accessToken = refreshed.data.accessToken;
      state.user = refreshed.data.user;
      sessionStorage.setItem(TOKEN_KEY, state.accessToken);
      return api(path, options, false);
    } catch (error) {
      clearSession();
      renderLogin();
      throw error;
    }
  }

  if (!response.ok) {
    const error = new Error(result?.error?.message || `Yêu cầu thất bại (${response.status})`);
    error.status = response.status;
    error.code = result?.error?.code;
    error.details = result?.error?.details || [];
    throw error;
  }
  return options.responseType === 'blob'
    ? { data: result, status: response.status }
    : { data: result?.data, meta: result?.meta, status: response.status };
}

function showLoginError(message) {
  const target = document.querySelector('#login-error');
  if (target) {
    target.hidden = !message;
    target.textContent = message || '';
  }
}

function renderLogin() {
  root.innerHTML = `
    <main class="login-page">
      <form class="login-card form" id="login-form">
        <div class="login-brand">
          <span class="brand-mark big" aria-hidden="true">🌱</span>
          <h1>Edge-AIoT Biochar</h1>
          <p class="muted">Giám sát sức khỏe đất và dữ liệu Biochar</p>
        </div>
        <div id="login-error" class="alert alert-error" role="alert" hidden></div>
        <label class="field"><span class="field-label">Tên đăng nhập hoặc email</span>
          <input name="username" autocomplete="username" required autofocus>
        </label>
        <label class="field"><span class="field-label">Mật khẩu</span>
          <input name="password" type="password" autocomplete="current-password" required>
        </label>
        <button class="btn btn-primary" type="submit">Đăng nhập</button>
        <p id="health-message" class="muted small center">Đang kiểm tra kết nối máy chủ…</p>
      </form>
    </main>`;
  api('/health', { public: true }, false)
    .then(({ data }) => {
      const message = document.querySelector('#health-message');
      if (message) message.textContent = `Đã kết nối PostgreSQL · ${data.domain_schemas} schema`;
    })
    .catch((error) => {
      const message = document.querySelector('#health-message');
      if (message) message.textContent = `Backend chưa sẵn sàng: ${error.message}`;
    });
}

function visiblePages() {
  return pages.filter((page) => !page.permission || state.user?.permissions?.includes(page.permission));
}

function renderShell(content, title = '') {
  const allowed = visiblePages();
  const currentPage = allowed.find((page) => page.id === state.page) || allowed[0];
  if (!currentPage) {
    clearSession();
    renderLogin();
    return;
  }
  state.page = currentPage.id;
  const groups = [...new Set(allowed.map((page) => page.group))];
  const navigation = groups.map((group) => `
    <section class="nav-group">
      <div class="nav-group-title">${escapeHtml(group)}</div>
      ${allowed.filter((page) => page.group === group).map((page) => `
        <a class="nav-item ${page.id === state.page ? 'active' : ''}" href="#${page.id}" data-page="${page.id}">
          <span aria-hidden="true">${page.icon}</span>${escapeHtml(page.title)}
        </a>`).join('')}
    </section>`).join('');
  const initials = (state.user?.fullName || state.user?.username || '?').slice(0, 1).toUpperCase();
  root.innerHTML = `
    <div class="shell">
      <aside class="sidebar">
        <a class="brand" href="#dashboard" data-page="dashboard">
          <span class="brand-mark" aria-hidden="true">🌱</span>
          <span><strong>Edge-AIoT Biochar</strong><small>Quản lý sức khỏe đất</small></span>
        </a>
        ${navigation}
      </aside>
      <main class="main">
        <header class="topbar">
          <div><strong>${escapeHtml(title || currentPage.title)}</strong></div>
          <div class="user-box">
            <a class="user-link" href="#account" data-page="account">
              <span class="avatar" aria-hidden="true">${escapeHtml(initials)}</span>
              <span>${escapeHtml(state.user?.fullName || state.user?.username)}
                <small>${escapeHtml(state.user?.roles?.join(', ') || 'Người dùng')}</small>
              </span>
            </a>
            <button class="btn btn-sm" type="button" data-action="logout">Đăng xuất</button>
          </div>
        </header>
        <section class="content" id="page-content">${content}</section>
      </main>
    </div>`;
}

function notice(message, kind = 'error') {
  const host = document.querySelector('#notice');
  if (!host) return;
  host.hidden = !message;
  host.className = `alert ${kind === 'success' ? 'alert-ok' : 'alert-error'}`;
  host.textContent = message || '';
}

function loadingPage() {
  return '<div class="spinner-full"><span class="spinner" aria-label="Đang tải"></span></div>';
}

function destroyDevicesMap() {
  if (state.deviceMap) {
    state.deviceMap.remove();
    state.deviceMap = null;
  }
}

function validCoordinate(latitude, longitude) {
  if (latitude == null || longitude == null || latitude === '' || longitude === '') return false;
  const lat = Number(latitude);
  const lon = Number(longitude);
  return Number.isFinite(lat) && Number.isFinite(lon)
    && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
}

function deviceCoordinate(device, includeGateway = true) {
  if (validCoordinate(device.node_latitude, device.node_longitude)) {
    return { latitude: device.node_latitude, longitude: device.node_longitude, source: 'node' };
  }
  if (validCoordinate(device.plot_latitude, device.plot_longitude)) {
    return { latitude: device.plot_latitude, longitude: device.plot_longitude, source: 'plot' };
  }
  if (includeGateway && validCoordinate(device.gateway_latitude, device.gateway_longitude)) {
    return { latitude: device.gateway_latitude, longitude: device.gateway_longitude, source: 'gateway' };
  }
  return { latitude: null, longitude: null, source: 'none' };
}

function connectionState(status) {
  const normalized = String(status || '').toUpperCase();
  if (['ONLINE', 'ACTIVE', 'UP', 'CONNECTED'].includes(normalized)) return 'online';
  if (['OFFLINE', 'INACTIVE', 'DOWN', 'DISCONNECTED', 'RETIRED', 'REMOVED'].includes(normalized)) return 'offline';
  return 'unknown';
}

function connectionLabel(state) {
  return { online: 'Đang kết nối', offline: 'Mất kết nối', unknown: 'Chưa xác định' }[state] || 'Chưa xác định';
}

function connectionMarkup(state, status) {
  return `<span class="connection-status connection-${state}"><i></i>${escapeHtml(connectionLabel(state))}${status ? ` · ${escapeHtml(status)}` : ''}</span>`;
}

function deviceIcon(type, state) {
  return window.L.divIcon({
    className: `leaflet-device-icon ${type}-icon status-${state}`,
    html: `<span><b>${type === 'gateway' ? 'G' : 'N'}</b></span><i class="device-status-dot" aria-label="${escapeHtml(connectionLabel(state))}"></i>`,
    iconSize: type === 'gateway' ? [34, 34] : [30, 30],
    iconAnchor: type === 'gateway' ? [17, 17] : [15, 15],
  });
}

function initDevicesMap() {
  const container = document.querySelector('#devices-map');
  if (!container || !window.L) return;
  const { gateways, nodes } = state.deviceMapPoints;
  const points = [...gateways, ...nodes];
  if (!points.length) return;

  const map = window.L.map(container, { scrollWheelZoom: false });
  state.deviceMap = map;
  window.L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors', maxZoom: 19,
  }).addTo(map);
  const bounds = [];
  gateways.forEach((gateway) => {
    const marker = window.L.marker([gateway.latitude, gateway.longitude], { icon: deviceIcon('gateway', gateway.connectionState) })
      .addTo(map)
      .bindPopup(`<div class="map-popup"><strong>Gateway ${escapeHtml(gateway.code)}</strong>
        <div class="map-popup-status">${connectionMarkup(gateway.connectionState, gateway.status)}</div>
        <dl><dt>Model</dt><dd>${escapeHtml(gateway.model || '—')}</dd>
        <dt>Node</dt><dd>${escapeHtml(gateway.nodeCodes || 'Chưa có node')}</dd>
        <dt>Hoạt động gần nhất</dt><dd>${dateText(gateway.lastSeenAt)}</dd>
        <dt>Tọa độ</dt><dd>${numberText(gateway.latitude, 6)}, ${numberText(gateway.longitude, 6)}</dd></dl></div>`);
    bounds.push(marker.getLatLng());
  });
  nodes.forEach((node) => {
    const marker = window.L.marker([node.latitude, node.longitude], { icon: deviceIcon('node', node.connectionState) })
      .addTo(map)
      .bindPopup(`<div class="map-popup"><strong>Node ${escapeHtml(node.code)}</strong>
        <div class="map-popup-status">${connectionMarkup(node.connectionState, node.status)}</div>
        <dl><dt>Gateway</dt><dd>${escapeHtml(node.gatewayCode || '—')}</dd>
        <dt>Model</dt><dd>${escapeHtml(node.model || '—')}</dd>
        <dt>Ô thí nghiệm</dt><dd>${escapeHtml(node.plotCode || 'Chưa gán ô')}</dd>
        <dt>Cảm biến</dt><dd>${escapeHtml(node.sensorCodes || 'Chưa có cảm biến')}</dd>
        <dt>Hoạt động gần nhất</dt><dd>${dateText(node.lastSeenAt)}</dd>
        <dt>Tọa độ</dt><dd>${numberText(node.latitude, 6)}, ${numberText(node.longitude, 6)}${node.coordinateSource === 'plot' ? ' <span class="small">(tọa độ ô)</span>' : ''}</dd></dl>
        <button class="btn btn-sm map-monitor-button" data-action="monitor-node" data-node-id="${escapeHtml(node.id)}">Xem dữ liệu cảm biến</button></div>`);
    bounds.push(marker.getLatLng());
  });
  map.fitBounds(window.L.latLngBounds(bounds), { padding: [30, 30], maxZoom: 17 });
}

async function navigate(pageId) {
  const allowedPages = visiblePages();
  const page = allowedPages.find((item) => item.id === pageId) || allowedPages[0];
  if (!page) return;
  destroyDevicesMap();
  state.page = page.id;
  const renderId = ++state.renderId;
  renderShell(loadingPage(), page.title);
  try {
    const content = await renderPage(page.id);
    if (renderId === state.renderId) {
      renderShell(content, page.title);
      if (page.id === 'devices') initDevicesMap();
    }
  } catch (error) {
    if (!state.user) {
      renderLogin();
    } else if (renderId === state.renderId) {
      renderShell(`<div id="notice" class="alert alert-error" role="alert">${escapeHtml(error.message)}</div>`, page.title);
    }
  }
}

async function renderPage(pageId) {
  if (pageId.startsWith('tv3-')) return renderTv3Page(pageId, api, state.user);
  if (pageId.startsWith('tv4-')) return renderTv4Page(pageId, api, state.user);
  if (pageId.startsWith('tv5-')) return renderTv5Page(pageId, api, state.user);
  if (pageId.startsWith('tv6-')) return renderTv6Page(pageId, api, state.user);
  if (pageId === 'dashboard') return renderDashboard();
  if (pageId === 'devices') return renderDevices();
  if (pageId === 'monitoring') return renderMonitoring();
  if (pageId === 'users') return renderUsers();
  if (pageId === 'organizations') return renderOrganizations();
  if (pageId === 'roles') return renderRoles();
  if (pageId === 'api-keys') return renderApiKeys();
  if (pageId === 'audit') return renderAudit();
  if (pageId === 'ref') return renderReferenceParameters();
  if (pageId === 'system') return renderSystemStatus();
  if (pageId === 'account') return renderAccount();
  return '<div class="card">Không tìm thấy trang.</div>';
}

async function renderDashboard() {
  const { data } = await api('/dashboard/summary');
  const acceptance = data.acceptance;
  const overview = [
    { label: 'Tổng KPI nghiệm thu', value: acceptance.total, className: '' },
    { label: 'KPI đạt', value: acceptance.passed, className: 'stat-ok' },
    { label: 'KPI chưa đạt', value: acceptance.failed, className: 'stat-bad' },
    { label: 'KPI chưa có dữ liệu', value: acceptance.pending, className: 'stat-warn' },
    { label: 'Ô thí nghiệm', value: data.plots.length, className: '' },
    { label: 'Cảnh báo đang mở', value: data.open_alerts, className: data.open_alerts ? 'stat-warn' : 'stat-ok' },
  ].map((item) => `<article class="stat ${item.className}">
    <div class="stat-label">${escapeHtml(item.label)}</div>
    <div class="stat-value">${numberText(item.value, 0)}</div>
  </article>`).join('');
  const cards = data.acceptance.kpis.map((kpi) => {
    const stateClass = kpi.passed === true ? 'stat-ok' : kpi.passed === false ? 'stat-bad' : 'stat-warn';
    const stateText = kpi.passed === true ? 'Đạt' : kpi.passed === false ? 'Chưa đạt' : 'Chưa có dữ liệu';
    return `<article class="stat ${stateClass}">
      <div class="stat-label">${escapeHtml(kpi.name_vi)}</div>
      <div class="stat-value">${numberText(kpi.current_value)} <span class="stat-unit">${escapeHtml(kpi.unit)}</span></div>
      <div class="small muted">Mục tiêu ${escapeHtml(kpi.comparator)} ${numberText(kpi.target_value)} · ${stateText}</div>
    </article>`;
  }).join('');
  const plots = data.plots.map((plot) => `<tr>
    <td><strong>${escapeHtml(plot.plot_code)}</strong><div class="small muted">${escapeHtml(plot.soil_type || '—')}</div></td>
    <td>${escapeHtml(plot.site_code || '—')}</td>
    <td>${escapeHtml(plot.treatment_code || 'Chưa gán nghiệm thức')}
      <div class="small muted">${plot.biochar_dose_kg_m2 == null ? '—' : `${numberText(plot.biochar_dose_kg_m2)} kg/m²`}</div></td>
    <td><strong>${escapeHtml(plot.gateway_code || 'Chưa có gateway')}</strong>
      <div>${dashboardStatusBadge(plot.gateway_status, 'Gateway')}</div>
      <div class="small">${escapeHtml(plot.node_code || 'Chưa có node')} · ${dashboardStatusBadge(plot.node_status, 'Node')}</div></td>
    <td>${dateText(plot.last_reading_at)}</td>
    <td>${numberText(plot.ph)} / ${numberText(plot.ec, 3)} / ${plot.soil_moisture == null ? '—' : `${numberText(plot.soil_moisture)}%`}</td>
    <td>${numberText(plot.sqi_value, 3)} ${escapeHtml(plot.health_class || '')}</td>
    <td>${numberText(plot.open_alerts, 0)}</td>
  </tr>`).join('');
  return `<div id="notice" hidden></div>
    <div class="page-header"><div><h1>Tổng quan</h1><p class="muted">Cập nhật ${dateText(data.generated_at)}</p></div>
      <div class="page-actions"><button class="btn" type="button" data-action="refresh-page">Làm mới</button></div></div>
    <div class="grid-3">${overview}</div>
    <h2 class="section-title">KPI nghiệm thu</h2>
    <div class="grid-3">${cards}</div>
    <article class="card">
      <div class="card-head"><h2>Trạng thái các ô thí nghiệm</h2></div>
      <div class="table-wrap"><table class="table"><thead><tr>
        <th>Ô / đất</th><th>Địa điểm</th><th>Nghiệm thức / Biochar</th><th>Gateway / Node</th>
        <th>Lần đo gần nhất</th><th>pH / EC / ẩm</th><th>SQI / sức khỏe</th><th>Cảnh báo</th>
      </tr></thead><tbody>${plots || '<tr><td class="empty" colspan="8">Chưa có dữ liệu ô thí nghiệm</td></tr>'}</tbody></table></div>
    </article>`;
}

function dashboardStatusBadge(value, label) {
  const status = String(value || '');
  const normalized = status.toUpperCase();
  const style = ['ONLINE', 'ACTIVE', 'CONNECTED'].includes(normalized)
    ? 'badge-ok'
    : ['OFFLINE', 'ERROR', 'FAULT', 'DISCONNECTED'].includes(normalized) ? 'badge-bad' : 'badge-warn';
  return `<span class="badge ${style}">${escapeHtml(status || `Chưa có ${label}`)}</span>`;
}

async function renderDevices() {
  const { data } = await api('/devices');
  const nodes = [...new Map(data.devices
    .filter((device) => device.node_id)
    .map((device) => [device.node_id, device])).values()];
  const gateways = [...new Map(data.devices
    .filter((device) => validCoordinate(device.gateway_latitude, device.gateway_longitude))
    .map((device) => [device.gateway_id, {
      code: device.gateway_code,
      model: device.gateway_model,
      latitude: Number(device.gateway_latitude),
      longitude: Number(device.gateway_longitude),
      status: device.gateway_status,
      connectionState: connectionState(device.gateway_status),
      lastSeenAt: device.gateway_last_seen_at,
      nodeCodes: [...new Set(data.devices.filter((item) => item.gateway_id === device.gateway_id && item.node_code).map((item) => item.node_code))].join(', '),
    }])).values()];
  const locatedNodes = nodes
    .map((node) => ({ node, coordinate: deviceCoordinate(node, false) }))
    .filter(({ coordinate }) => validCoordinate(coordinate.latitude, coordinate.longitude));
  const locatedNodePoints = locatedNodes.map(({ node, coordinate }) => ({
    id: node.node_id,
    code: node.node_code,
    gatewayCode: node.gateway_code,
    plotCode: node.plot_code,
    model: node.mcu_model,
    status: node.node_status,
    connectionState: connectionState(node.node_status),
    lastSeenAt: node.node_last_seen_at,
    sensorCodes: [...new Set(data.devices.filter((item) => item.node_id === node.node_id && item.sensor_code).map((item) => item.sensor_code))].join(', '),
    coordinateSource: coordinate.source,
    latitude: Number(coordinate.latitude),
    longitude: Number(coordinate.longitude),
  }));
  state.deviceMapPoints = { gateways, nodes: locatedNodePoints };
  const rows = data.devices.map((device) => {
    const coordinate = deviceCoordinate(device);
    const latitude = coordinate.latitude;
    const longitude = coordinate.longitude;
    const location = latitude != null && longitude != null
      ? `<a href="https://www.openstreetmap.org/?mlat=${encodeURIComponent(latitude)}&mlon=${encodeURIComponent(longitude)}" target="_blank" rel="noopener noreferrer">${numberText(latitude, 6)}, ${numberText(longitude, 6)}</a>`
      : '—';
    const status = device.sensor_status || device.node_status || device.gateway_status || '—';
    return `<tr>
      <td><strong>${escapeHtml(device.gateway_code || '—')}</strong><div class="small muted">${escapeHtml(device.gateway_model || '')}</div></td>
      <td>${escapeHtml(device.node_code || '—')}<div class="small muted">${escapeHtml(device.plot_code || 'Chưa gán ô')}</div></td>
      <td>${escapeHtml(device.sensor_code || '—')}<div class="small muted">${escapeHtml(device.sensor_model || '')}</div></td>
      <td><span class="badge ${status === 'ONLINE' || status === 'ACTIVE' ? 'badge-ok' : 'badge-warn'}">${escapeHtml(status)}</span></td>
      <td>${location}</td>
      <td>${dateText(device.node_last_seen_at || device.gateway_last_seen_at)}</td>
      <td>${device.sensor_id ? `<button class="btn btn-sm" data-action="monitor-sensor" data-id="${escapeHtml(device.sensor_id)}">Theo dõi</button>` : ''}</td>
    </tr>`;
  }).join('');
  return `<div id="notice" hidden></div>
    <div class="page-header"><div><h1>Bản đồ thiết bị</h1><p class="muted">${nodes.length} node · ${data.count} bản ghi thiết bị</p></div>
      <div class="page-actions"><button class="btn" data-action="refresh-page">Làm mới</button></div></div>
    <article class="card">
      <div class="card-head"><div><h2>Vị trí gateway và node</h2><p class="small muted">Node dùng GPS riêng; nếu chưa có, dùng tọa độ ô thí nghiệm làm vị trí đại diện.</p></div></div>
      ${gateways.length || locatedNodePoints.length
        ? `<div id="devices-map" class="iot-map" role="application" aria-label="Bản đồ gateway và node"></div>
          <div class="map-legend"><span><i class="map-legend-marker gateway-legend">G</i> Gateway (${gateways.length})</span><span><i class="map-legend-marker node-legend">N</i> Node (${locatedNodePoints.length})</span><span><i class="map-legend-status status-online"></i> Đang kết nối</span><span><i class="map-legend-status status-offline"></i> Mất kết nối</span><span><i class="map-legend-status status-unknown"></i> Chưa xác định</span></div>`
        : '<div class="empty muted">Chưa có gateway hoặc node nào được gán tọa độ GPS hợp lệ.</div>'}
    </article>
    <article class="card"><div class="card-head"><h2>Gateway, node và cảm biến</h2></div>
      <div class="table-wrap"><table class="table"><thead><tr>
        <th>Gateway</th><th>Node / ô</th><th>Cảm biến</th><th>Trạng thái</th><th>Tọa độ</th><th>Gần nhất</th><th></th>
      </tr></thead><tbody>${rows || '<tr><td class="empty" colspan="7">Chưa có thiết bị.</td></tr>'}</tbody></table></div>
    </article>`;
}

function chartSvg(readings, series) {
  const ordered = [...readings].sort((a, b) => new Date(a.measured_at) - new Date(b.measured_at));
  const width = 760;
  const height = 210;
  const pad = { top: 24, right: 18, bottom: 30, left: 42 };
  const values = series.flatMap((item) => ordered.map((reading) => Number(reading[item.key])))
    .filter((value) => Number.isFinite(value));
  if (!values.length) return '<div class="empty muted">Chưa có dữ liệu hợp lệ để vẽ biểu đồ.</div>';
  let min = Math.min(...values);
  let max = Math.max(...values);
  if (min === max) { min -= 1; max += 1; }
  const x = (index) => pad.left + (ordered.length === 1 ? 0 : index * (width - pad.left - pad.right) / (ordered.length - 1));
  const y = (value) => height - pad.bottom - (value - min) * (height - pad.top - pad.bottom) / (max - min);
  const paths = series.map((item) => {
    const points = ordered.map((reading, index) => {
      const value = Number(reading[item.key]);
      return Number.isFinite(value) ? `${x(index).toFixed(1)},${y(value).toFixed(1)}` : null;
    }).filter(Boolean);
    return points.length ? `<polyline points="${points.join(' ')}" fill="none" stroke="${item.color}" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round"/>` : '';
  }).join('');
  const grid = [0, .5, 1].map((ratio) => {
    const value = max - (max - min) * ratio;
    const lineY = y(value);
    return `<line x1="${pad.left}" x2="${width - pad.right}" y1="${lineY}" y2="${lineY}" class="chart-grid"/><text x="${pad.left - 8}" y="${lineY + 4}" text-anchor="end" class="chart-axis">${numberText(value)}</text>`;
  }).join('');
  const first = ordered[0]?.measured_at;
  const last = ordered[ordered.length - 1]?.measured_at;
  const legend = series.map((item) => `<span><i style="background:${item.color}"></i>${escapeHtml(item.label)}</span>`).join('');
  return `<div class="timeseries-chart"><div class="chart-legend">${legend}</div><svg viewBox="0 0 ${width} ${height}" role="img" aria-label="${escapeHtml(series.map((item) => item.label).join(', '))} theo thời gian">${grid}${paths}<text x="${pad.left}" y="${height - 7}" class="chart-axis">${escapeHtml(dateText(first))}</text><text x="${width - pad.right}" y="${height - 7}" text-anchor="end" class="chart-axis">${escapeHtml(dateText(last))}</text></svg></div>`;
}

function rawPayloadText(payload) {
  if (payload == null) return 'Không có payload thô';
  try { return JSON.stringify(payload, null, 2); } catch { return String(payload); }
}

async function renderMonitoring() {
  const filters = state.readingFilters;
  const query = new URLSearchParams({ limit: filters.limit || '100' });
  if (filters.node_id) query.set('node_id', filters.node_id);
  if (filters.sensor_id) query.set('sensor_id', filters.sensor_id);
  if (filters.plot_id) query.set('plot_id', filters.plot_id);
  if (filters.from) query.set('from', new Date(filters.from).toISOString());
  if (filters.to) query.set('to', new Date(filters.to).toISOString());
  const [{ data: devices }, { data: result }] = await Promise.all([
    api('/devices'), api(`/devices/readings?${query}`),
  ]);
  const sensors = [...new Map(devices.devices
    .filter((device) => device.sensor_id)
    .map((device) => [device.sensor_id, device])).values()];
  const sensorNames = new Map(sensors.map((sensor) => [sensor.sensor_id, sensor.sensor_code]));
  const plots = [...new Map(devices.devices.filter((device) => device.plot_id)
    .map((device) => [device.plot_id, device.plot_code])).entries()];
  const options = sensors.map((sensor) => `<option value="${escapeHtml(sensor.sensor_id)}" ${sensor.sensor_id === filters.sensor_id ? 'selected' : ''}>
    ${escapeHtml(sensor.sensor_code)} · ${escapeHtml(sensor.node_code || 'Chưa có node')} · ${escapeHtml(sensor.plot_code || 'Chưa gán ô')}
  </option>`).join('');
  const plotOptions = plots.map(([id, code]) => `<option value="${escapeHtml(id)}" ${id === filters.plot_id ? 'selected' : ''}>${escapeHtml(code)}</option>`).join('');
  const readings = result.readings || [];
  const suspectCount = readings.filter((reading) => ['SUSPECT', 'INVALID'].includes(reading.quality_status)).length;
  const calibratedCount = readings.filter((reading) => reading.calibration_applied).length;
  const validCount = readings.filter((reading) => reading.quality_status === 'VALID').length;
  const rows = readings.map((reading) => `<tr>
    <td>${dateText(reading.measured_at)}</td><td>${escapeHtml(sensorNames.get(reading.sensor_id) || reading.sensor_id)}</td>
    <td>${numberText(reading.ph)} / ${numberText(reading.ec, 3)}</td>
    <td>${numberText(reading.soil_moisture)}% / ${numberText(reading.soil_temperature)}°C</td>
    <td>${numberText(reading.n)} / ${numberText(reading.p)} / ${numberText(reading.k)}</td>
    <td><span class="badge ${reading.quality_status === 'VALID' ? 'badge-ok' : reading.quality_status === 'INVALID' ? 'badge-bad' : 'badge-warn'}">${escapeHtml(reading.quality_status || 'RAW')}</span>
      ${(reading.quality_flags || []).map((flag) => `<span class="badge">${escapeHtml(flag)}</span>`).join('')}<div class="small muted">Timestamp: ${reading.timestamp_valid ? 'hợp lệ' : 'cần kiểm tra'}</div></td>
    <td>${reading.calibration_applied ? 'Có' : 'Không'}</td>
    <td><details class="raw-reading"><summary>Xem raw</summary><pre>${escapeHtml(rawPayloadText(reading.raw_payload))}</pre></details></td>
  </tr>`).join('');
  const selectedNode = filters.node_id
    ? devices.devices.find((device) => device.node_id === filters.node_id)?.node_code
    : '';
  const emptyMessage = filters.node_id ? 'Chưa có dữ liệu cho node này' : 'Không có số đo phù hợp.';
  const selectedPlot = filters.plot_id ? plots.find(([id]) => id === filters.plot_id)?.[1] : '';
  return `<div id="notice" hidden></div>
    <div class="page-header"><div><h1>Giám sát cảm biến</h1><p class="muted">Theo dõi dữ liệu đã làm sạch, payload thô và cờ kiểm soát chất lượng theo thời gian.</p></div></div>
    ${selectedNode ? `<div class="alert alert-ok">Đang xem dữ liệu của node <strong>${escapeHtml(selectedNode)}</strong>.</div>` : ''}
    ${selectedPlot ? `<div class="alert alert-ok">Đang lọc theo ô <strong>${escapeHtml(selectedPlot)}</strong>.</div>` : ''}
    <form id="reading-filter" class="toolbar card">
      <input type="hidden" name="node_id" value="${escapeHtml(filters.node_id)}">
      <label class="field grow"><span class="field-label">Cảm biến</span><select name="sensor_id">
        <option value="">Tất cả cảm biến</option>${options}</select></label>
      <label class="field"><span class="field-label">Ô thí nghiệm</span><select name="plot_id"><option value="">Tất cả ô</option>${plotOptions}</select></label>
      <label class="field"><span class="field-label">Từ thời điểm</span><input name="from" type="datetime-local" value="${escapeHtml(filters.from)}"></label>
      <label class="field"><span class="field-label">Đến thời điểm</span><input name="to" type="datetime-local" value="${escapeHtml(filters.to)}"></label>
      <label class="field"><span class="field-label">Số bản ghi</span><input name="limit" type="number" min="1" max="500" value="${escapeHtml(filters.limit)}"></label>
      <button class="btn btn-primary" type="submit">Lọc dữ liệu</button>
    </form>
    <div class="grid-3">
      <article class="stat"><div class="stat-label">Số bản ghi</div><div class="stat-value">${readings.length}</div></article>
      <article class="stat ${suspectCount ? 'stat-warn' : 'stat-ok'}"><div class="stat-label">Nghi ngờ / không hợp lệ</div><div class="stat-value">${suspectCount}</div></article>
      <article class="stat"><div class="stat-label">Hợp lệ / đã hiệu chuẩn</div><div class="stat-value">${validCount} <span class="stat-unit">/ ${calibratedCount}</span></div></article>
    </div>
    <article class="card"><div class="card-head"><div><h2>Biểu đồ theo thời gian</h2><p class="small muted">Giá trị dùng để vẽ là các trường đã làm sạch trong sensor reading.</p></div></div>
      <div class="monitor-chart-grid">
        <section><h3>pH</h3>${chartSvg(readings, [{ key: 'ph', label: 'pH', color: '#2563a6' }])}</section>
        <section><h3>EC</h3>${chartSvg(readings, [{ key: 'ec', label: 'EC', color: '#1f7a4d' }])}</section>
        <section><h3>Độ ẩm</h3>${chartSvg(readings, [{ key: 'soil_moisture', label: 'Độ ẩm (%)', color: '#0f766e' }])}</section>
        <section><h3>N / P / K</h3>${chartSvg(readings, [{ key: 'n', label: 'N', color: '#b45309' }, { key: 'p', label: 'P', color: '#7c3aed' }, { key: 'k', label: 'K', color: '#dc2626' }])}</section>
      </div>
    </article>
    <article class="card"><div class="table-wrap"><table class="table"><thead><tr>
      <th>Thời điểm đo</th><th>Sensor ID</th><th>Đã làm sạch: pH / EC</th><th>Đã làm sạch: ẩm / nhiệt độ</th><th>Đã làm sạch: N / P / K</th><th>Cờ QC</th><th>Hiệu chuẩn</th><th>Dữ liệu thô</th>
    </tr></thead><tbody>${rows || `<tr><td class="empty" colspan="8">${emptyMessage}</td></tr>`}</tbody></table></div></article>`;
}

async function renderUsers() {
  const canWrite = state.user.permissions.includes('iam.write');
  const pageSize = 20;
  const query = new URLSearchParams({ page: String(state.userPage), limit: String(pageSize) });
  if (state.userQuery) query.set('q', state.userQuery);
  if (state.userActive) query.set('active', state.userActive);
  if (state.userRole) query.set('role', state.userRole);
  const [{ data: users, meta }, { data: roles }, { data: organizations }] = await Promise.all([
    api(`/users?${query}`), api('/roles'), api('/organizations'),
  ]);
  const roleOptions = roles.map((role) => `<option value="${escapeHtml(role.role_code)}" ${role.role_code === 'VIEWER' ? 'selected' : ''}>${escapeHtml(role.role_code)} — ${escapeHtml(role.name)}</option>`).join('');
  const roleFilters = roles.map((role) => `<option value="${escapeHtml(role.role_code)}" ${state.userRole === role.role_code ? 'selected' : ''}>${escapeHtml(role.role_code)}</option>`).join('');
  const organizationOptions = organizations.map((org) => `<option value="${escapeHtml(org.id)}">${escapeHtml(org.name)} (${escapeHtml(org.code)})</option>`).join('');
  const actionHeader = canWrite ? '<th>Thao tác</th>' : '';
  const rows = users.map((user) => `<tr>
    <td><strong>${escapeHtml(user.username)}</strong><div class="small muted">${escapeHtml(user.email)}</div></td>
    <td>${escapeHtml(user.full_name)}</td>
    <td>${user.roles.map((role) => `<span class="badge">${escapeHtml(role)}</span>`).join(' ') || '—'}</td>
    <td>${escapeHtml(user.organization_name || '—')}</td>
    <td><span class="badge ${user.is_active ? 'badge-ok' : 'badge-bad'}">${user.is_active ? 'Hoạt động' : 'Đã khóa'}</span></td>
    <td>${dateText(user.last_login_at)}</td>
    ${canWrite ? `<td><div class="row-actions">
      <button class="btn btn-sm" data-action="edit-user" data-id="${escapeHtml(user.id)}">Sửa</button>
      <button class="btn btn-sm" data-action="reset-user-password" data-id="${escapeHtml(user.id)}" data-name="${escapeHtml(user.username)}">Đặt lại mật khẩu</button>
      <button class="btn btn-sm btn-danger" data-action="delete-user" data-id="${escapeHtml(user.id)}" data-name="${escapeHtml(user.username)}">
        Xóa</button>
    </div></td>` : ''}
  </tr>`).join('');
  const total = Number(meta?.total ?? users.length);
  const pageCount = Math.max(1, Math.ceil(total / pageSize));
  if (state.userPage > pageCount) {
    state.userPage = pageCount;
    return renderUsers();
  }
  const resetPassword = state.resetPassword ? `<div class="alert alert-ok" role="status">
    <div><strong>Mật khẩu tạm của ${escapeHtml(state.resetPassword.username)} — chỉ hiển thị lần này.</strong>
      <div class="small">${escapeHtml(state.resetPassword.warning)}</div>
      <code class="secret">${escapeHtml(state.resetPassword.password)}</code></div>
    <button class="btn btn-sm" type="button" data-action="dismiss-reset-password">Đã sao lưu</button>
  </div>` : '';
  const editor = canWrite ? renderUserEditor(users.find((user) => user.id === state.editingUserId), roles, organizations) : '';
  return `<div id="notice" hidden></div>
    <div class="page-header"><div><h1>Người dùng</h1><p class="muted">${total} tài khoản</p></div></div>
    ${resetPassword}
    <article class="card">
      <form id="user-filter" class="toolbar">
        <label class="field grow"><span class="field-label">Tìm theo tên, username hoặc email</span>
          <input name="q" value="${escapeHtml(state.userQuery)}" maxlength="100"></label>
        <label class="field"><span class="field-label">Trạng thái</span><select name="active">
          <option value="">Tất cả</option>
          <option value="true" ${state.userActive === 'true' ? 'selected' : ''}>Hoạt động</option>
          <option value="false" ${state.userActive === 'false' ? 'selected' : ''}>Đã khóa</option>
        </select></label>
        <label class="field"><span class="field-label">Vai trò</span><select name="role">
          <option value="">Tất cả</option>${roleFilters}
        </select></label>
        <button class="btn btn-primary" type="submit">Tìm kiếm</button>
      </form>
      ${canWrite ? `<details class="card">
        <summary><strong>Tạo tài khoản</strong></summary>
        <form id="create-user-form" class="form grid-2" style="padding-top:16px">
          <label class="field"><span class="field-label">Username</span><input name="username" required minlength="3" maxlength="64" pattern="[a-zA-Z0-9_.\\-]+"></label>
          <label class="field"><span class="field-label">Email</span><input name="email" type="email" required maxlength="255"></label>
          <label class="field"><span class="field-label">Họ tên</span><input name="full_name" required maxlength="255"></label>
          <label class="field"><span class="field-label">Mật khẩu ban đầu</span><input name="password" type="password" required minlength="8" maxlength="72" autocomplete="new-password"></label>
          <label class="field"><span class="field-label">Vai trò (có thể chọn nhiều)</span><select name="role_codes" multiple>${roleOptions}</select></label>
          <label class="field"><span class="field-label">Tổ chức (không bắt buộc)</span><select name="organization_id"><option value="">Không gán tổ chức</option>${organizationOptions}</select></label>
          <div><button class="btn btn-primary" type="submit">Tạo người dùng</button></div>
        </form>
      </details>` : ''}
      <div class="table-wrap"><table class="table"><thead><tr><th>Tài khoản</th><th>Họ tên</th><th>Vai trò</th><th>Tổ chức</th><th>Trạng thái</th><th>Đăng nhập gần nhất</th>${actionHeader}</tr></thead>
      <tbody>${rows || `<tr><td colspan="${canWrite ? 7 : 6}" class="empty">Không tìm thấy người dùng</td></tr>`}</tbody></table></div>
      <div class="pager"><span class="muted">Trang ${state.userPage} / ${pageCount} · ${total} tài khoản</span>
        <div class="row-actions">
          <button class="btn btn-sm" type="button" data-action="users-page" data-page="${Math.max(1, state.userPage - 1)}" ${state.userPage <= 1 ? 'disabled' : ''}>Trước</button>
          <button class="btn btn-sm" type="button" data-action="users-page" data-page="${Math.min(pageCount, state.userPage + 1)}" ${state.userPage >= pageCount ? 'disabled' : ''}>Sau</button>
        </div>
      </div>
    </article>
    ${editor}`;
}

function renderUserEditor(user, roles, organizations) {
  if (!user) return '';
  const roleOptions = roles.map((role) => `<option value="${escapeHtml(role.role_code)}" ${user.roles.includes(role.role_code) ? 'selected' : ''}>${escapeHtml(role.role_code)} — ${escapeHtml(role.name)}</option>`).join('');
  const organizationOptions = organizations.map((org) => `<option value="${escapeHtml(org.id)}" ${String(user.organization_id) === String(org.id) ? 'selected' : ''}>${escapeHtml(org.name)} (${escapeHtml(org.code)})</option>`).join('');
  const roleField = user.id === state.user.id
    ? `<div class="field"><span class="field-label">Vai trò</span><div>${user.roles.map((role) => `<span class="badge">${escapeHtml(role)}</span>`).join(' ') || '—'}<div class="small muted">Không thể thay đổi vai trò của chính mình tại đây.</div></div></div>`
    : `<label class="field"><span class="field-label">Vai trò</span><select name="role_codes" multiple>${roleOptions}</select></label>`;
  return `<div class="modal-backdrop" role="presentation">
    <section class="modal modal-wide" role="dialog" aria-modal="true" aria-labelledby="edit-user-title">
      <div class="modal-head"><h2 id="edit-user-title">Sửa người dùng: ${escapeHtml(user.username)}</h2>
        <button class="btn btn-sm" type="button" data-action="close-user-edit" aria-label="Đóng">Đóng</button></div>
      <form id="edit-user-form" class="modal-body form grid-2">
        <label class="field"><span class="field-label">Họ tên</span><input name="full_name" value="${escapeHtml(user.full_name)}" required maxlength="255"></label>
        <label class="field"><span class="field-label">Email</span><input name="email" type="email" value="${escapeHtml(user.email)}" required maxlength="255"></label>
        <label class="field"><span class="field-label">Tổ chức</span><select name="organization_id">
          <option value="">Không gán tổ chức</option>${organizationOptions}
        </select></label>
        ${roleField}
        <div class="modal-foot"><button class="btn" type="button" data-action="close-user-edit">Hủy</button>
          <button class="btn btn-primary" type="submit">Lưu thay đổi</button></div>
      </form>
    </section>
  </div>`;
}

async function renderOrganizations() {
  const { data: organizations } = await api('/organizations');
  const canWrite = state.user.permissions.includes('iam.write');
  const rows = organizations.map((org) => `<tr>
    <td><strong>${escapeHtml(org.name)}</strong><div class="small muted">${escapeHtml(org.code)}</div></td>
    <td><span class="badge">${escapeHtml(org.org_type)}</span></td>
    <td>${numberText(org.user_count, 0)}</td>
    <td>${dateText(org.created_at)}</td>
    ${canWrite ? `<td><button class="btn btn-sm" data-action="edit-organization" data-id="${escapeHtml(org.id)}">Sửa</button></td>` : ''}
  </tr>`).join('');
  const editor = canWrite ? renderOrganizationEditor(organizations.find((org) => org.id === state.editingOrganizationId)) : '';
  const types = ['RESEARCH', 'UNIVERSITY', 'FARM', 'COMPANY', 'GOVERNMENT'];
  return `<div id="notice" hidden></div>
    <div class="page-header"><div><h1>Tổ chức</h1><p class="muted">${organizations.length} tổ chức</p></div></div>
    ${canWrite ? `<article class="card"><h2 class="card-head">Thêm tổ chức</h2>
      <form id="create-organization-form" class="form grid-2">
        <label class="field"><span class="field-label">Mã tổ chức</span><input name="code" required minlength="2" maxlength="32" pattern="[A-Za-z0-9_\\-]+"></label>
        <label class="field"><span class="field-label">Tên tổ chức</span><input name="name" required maxlength="255"></label>
        <label class="field"><span class="field-label">Loại tổ chức</span><select name="org_type">${types.map((type) => `<option value="${type}">${type}</option>`).join('')}</select></label>
        <div><button class="btn btn-primary" type="submit">Thêm tổ chức</button></div>
      </form>
    </article>` : ''}
    <article class="card"><div class="table-wrap"><table class="table"><thead><tr>
      <th>Tổ chức</th><th>Loại</th><th>Số người dùng</th><th>Ngày tạo</th>${canWrite ? '<th>Thao tác</th>' : ''}
    </tr></thead><tbody>${rows || `<tr><td colspan="${canWrite ? 5 : 4}" class="empty">Chưa có tổ chức</td></tr>`}</tbody></table></div></article>
    ${editor}`;
}

function renderOrganizationEditor(organization) {
  if (!organization) return '';
  const types = ['RESEARCH', 'UNIVERSITY', 'FARM', 'COMPANY', 'GOVERNMENT'];
  return `<div class="modal-backdrop" role="presentation">
    <section class="modal" role="dialog" aria-modal="true" aria-labelledby="edit-organization-title">
      <div class="modal-head"><h2 id="edit-organization-title">Sửa tổ chức: ${escapeHtml(organization.code)}</h2>
        <button class="btn btn-sm" type="button" data-action="close-organization-edit" aria-label="Đóng">Đóng</button></div>
      <form id="edit-organization-form" class="modal-body form">
        <label class="field"><span class="field-label">Mã tổ chức</span><input value="${escapeHtml(organization.code)}" disabled></label>
        <label class="field"><span class="field-label">Tên tổ chức</span><input name="name" value="${escapeHtml(organization.name)}" required maxlength="255"></label>
        <label class="field"><span class="field-label">Loại tổ chức</span><select name="org_type">${types.map((type) => `<option value="${type}" ${organization.org_type === type ? 'selected' : ''}>${type}</option>`).join('')}</select></label>
        <div class="modal-foot"><button class="btn" type="button" data-action="close-organization-edit">Hủy</button>
          <button class="btn btn-primary" type="submit">Lưu thay đổi</button></div>
      </form>
    </section>
  </div>`;
}

async function renderRoles() {
  const canAdmin = state.user.permissions.includes('iam.admin');
  const [{ data: roles }, { data: permissions }] = await Promise.all([api('/roles'), api('/permissions')]);
  const selected = roles.find((role) => role.id === state.roleId) || roles[0];
  if (!selected) return '<div class="card">Chưa có vai trò.</div>';
  state.roleId = selected.id;
  const { data: detail } = await api(`/roles/${selected.id}`);
  const groups = [...new Set(permissions.map((permission) => permission.domain))];
  const permissionContent = groups.map((domain) => `<section class="perm-group">
    <h3>${escapeHtml(domain)}</h3><div class="perm-grid">
      ${permissions.filter((permission) => permission.domain === domain).map((permission) => {
        const code = permission.permission_code;
        const checked = detail.permissions.some((item) => item.permission_code === code);
        const locked = selected.role_code === 'ADMIN' && ['iam.admin', 'iam.read', 'iam.write'].includes(code);
        return `<label class="${locked || !canAdmin ? 'locked' : ''}"><input type="checkbox" name="permission_codes" value="${escapeHtml(code)}" ${checked ? 'checked' : ''} ${locked || !canAdmin ? 'disabled' : ''}>
          <span><code>${escapeHtml(code)}</code></span></label>`;
      }).join('')}
    </div></section>`).join('');
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>Vai trò & quyền</h1><p class="muted">Cấu hình quyền hiệu lực theo vai trò.</p></div></div>
    <div class="roles-layout">
      <article class="card"><h2 class="card-head">Vai trò</h2>${roles.map((role) => `<button class="role-item ${role.id === selected.id ? 'active' : ''}" data-action="select-role" data-id="${escapeHtml(role.id)}">
        <strong>${escapeHtml(role.role_code)}</strong><small>${escapeHtml(role.name)} · ${role.active_user_count} người</small></button>`).join('')}</article>
      <article class="card"><div class="card-head"><div><h2>${escapeHtml(selected.name)}</h2><p class="muted">${escapeHtml(selected.description || '')}</p></div></div>
        <form id="permissions-form"><div class="checks-col">${permissionContent}</div>
          ${canAdmin ? '<button class="btn btn-primary" type="submit">Lưu quyền</button>' : ''}
        </form>
      </article>
    </div>`;
}

async function renderApiKeys() {
  const canManage = state.user.permissions.includes('iam.admin');
  const [{ data: keys }, { data: scopes }] = await Promise.all([api('/api-keys'), api('/api-keys/scopes')]);
  const scopeOptions = scopes.map((scope) => `<option value="${escapeHtml(scope)}">${escapeHtml(scope)}</option>`).join('');
  const rows = keys.map((key) => `<tr>
    <td><strong>${escapeHtml(key.label)}</strong><div class="mono muted">${escapeHtml(key.prefix)}…</div></td>
    <td>${key.scopes.map((scope) => `<span class="badge">${escapeHtml(scope)}</span>`).join(' ')}</td>
    <td><span class="badge ${key.status === 'ACTIVE' ? 'badge-ok' : 'badge-bad'}">${escapeHtml(key.status)}</span></td>
    <td>${dateText(key.last_used_at)}</td><td>${dateText(key.expires_at)}</td>
    ${canManage ? `<td>${key.status === 'ACTIVE' ? `<button class="btn btn-sm btn-danger" data-action="revoke-key" data-id="${escapeHtml(key.id)}">Thu hồi</button>` : ''}</td>` : ''}
  </tr>`).join('');
  const generated = state.generatedKey ? `<div class="alert alert-ok"><div><strong>API key chỉ hiển thị lần này.</strong><br>
    <code class="secret">${escapeHtml(state.generatedKey)}</code></div>
    <button class="btn btn-sm" data-action="dismiss-key">Đã lưu</button></div>` : '';
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>API keys</h1><p class="muted">Key bí mật chỉ lưu dạng SHA-256 và chỉ hiển thị một lần khi tạo.</p></div></div>
    ${generated}
    ${canManage ? `<article class="card"><h2 class="card-head">Tạo API key</h2>
      <form id="create-key-form" class="form grid-2">
        <label class="field"><span class="field-label">Nhãn</span><input name="label" required maxlength="128" placeholder="Gateway khu A"></label>
        <label class="field"><span class="field-label">Hết hạn sau (ngày, tùy chọn)</span><input name="expiresInDays" type="number" min="1" max="3650"></label>
        <label class="field"><span class="field-label">Phạm vi</span><select name="scopes" multiple required>${scopeOptions}</select></label>
        <div><button class="btn btn-primary" type="submit">Tạo key</button></div>
      </form>
    </article>` : ''}
    <article class="card"><h2 class="card-head">Danh sách key</h2><div class="table-wrap"><table class="table">
      <thead><tr><th>Nhãn / tiền tố</th><th>Phạm vi</th><th>Trạng thái</th><th>Dùng gần nhất</th><th>Hết hạn</th>${canManage ? '<th></th>' : ''}</tr></thead>
      <tbody>${rows || `<tr><td colspan="${canManage ? 6 : 5}" class="empty">Chưa có API key</td></tr>`}</tbody>
    </table></div></article>`;
}

async function renderAudit() {
  const [{ data: summary }, { data: audit }, { data: access }] = await Promise.all([
    api('/audit/summary'), api('/audit/logs?limit=20'), api('/audit/access-logs?limit=20'),
  ]);
  const rows = audit.map((entry) => `<tr><td>${dateText(entry.occurred_at)}</td>
    <td>${escapeHtml(entry.actor_username || entry.actor_type)}</td><td>${escapeHtml(entry.schema_name)}.${escapeHtml(entry.table_name)}</td>
    <td><span class="badge">${escapeHtml(entry.operation)}</span></td><td><code>${escapeHtml(JSON.stringify(entry.record_pk))}</code></td></tr>`).join('');
  const accessRows = access.map((entry) => `<tr><td>${dateText(entry.occurred_at)}</td><td>${escapeHtml(entry.username || entry.api_key_prefix || '—')}</td>
    <td>${escapeHtml(entry.action)}</td><td>${escapeHtml(entry.http_method || '')} ${escapeHtml(entry.resource || '')}</td><td>${entry.status_code ?? '—'}</td></tr>`).join('');
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>Nhật ký</h1><p class="muted">Hoạt động trong 24 giờ: ${summary.window_hours} giờ.</p></div></div>
    <div class="grid-3">
      <article class="stat"><div class="stat-label">Đăng nhập thành công</div><div class="stat-value">${summary.logins}</div></article>
      <article class="stat stat-warn"><div class="stat-label">Đăng nhập thất bại</div><div class="stat-value">${summary.failed_logins}</div></article>
      <article class="stat stat-bad"><div class="stat-label">Yêu cầu bị từ chối</div><div class="stat-value">${summary.denied_calls}</div></article>
    </div>
    <article class="card"><h2 class="card-head">Thay đổi dữ liệu</h2><div class="table-wrap"><table class="table">
      <thead><tr><th>Thời điểm</th><th>Người thực hiện</th><th>Bảng</th><th>Thao tác</th><th>Khóa bản ghi</th></tr></thead>
      <tbody>${rows || '<tr><td colspan="5" class="empty">Chưa có thay đổi</td></tr>'}</tbody></table></div></article>
    <article class="card"><h2 class="card-head">Truy cập gần đây</h2><div class="table-wrap"><table class="table">
      <thead><tr><th>Thời điểm</th><th>Người dùng / key</th><th>Loại</th><th>Endpoint</th><th>HTTP</th></tr></thead>
      <tbody>${accessRows || '<tr><td colspan="5" class="empty">Chưa có truy cập</td></tr>'}</tbody></table></div></article>`;
}

async function renderReferenceParameters() {
  const { data: parameters } = await api('/ref/parameters');
  const rows = parameters.map((item) => `<tr><td><code>${escapeHtml(item.parameter_code)}</code></td>
    <td>${escapeHtml(item.name_vi)}</td><td>${escapeHtml(item.category)}</td><td>${escapeHtml(item.unit)}</td>
    <td>${numberText(item.physical_min)} – ${numberText(item.physical_max)}</td><td>${escapeHtml(item.description || '')}</td></tr>`).join('');
  const canEdit = state.user.permissions.includes('iam.admin');
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>Danh mục chỉ tiêu</h1><p class="muted">Danh mục dùng chung cho cảm biến, phòng thí nghiệm và SQI.</p></div></div>
    ${canEdit ? `<article class="card"><h2 class="card-head">Thêm chỉ tiêu</h2><form id="create-parameter-form" class="form grid-3">
      <label class="field"><span class="field-label">Mã</span><input name="parameter_code" required maxlength="32" pattern="[A-Za-z][A-Za-z0-9_]*"></label>
      <label class="field"><span class="field-label">Tên tiếng Việt</span><input name="name_vi" required maxlength="128"></label>
      <label class="field"><span class="field-label">Đơn vị</span><input name="unit" required maxlength="32"></label>
      <label class="field"><span class="field-label">Nhóm</span><select name="category" required>
        ${['SOIL_CHEM','SOIL_PHYS','SOIL_BIO','BIOCHAR','PLANT','ENV'].map((category) => `<option>${category}</option>`).join('')}</select></label>
      <label class="field"><span class="field-label">Giá trị nhỏ nhất</span><input name="physical_min" type="number" step="any"></label>
      <label class="field"><span class="field-label">Giá trị lớn nhất</span><input name="physical_max" type="number" step="any"></label>
      <div><button class="btn btn-primary" type="submit">Thêm chỉ tiêu</button></div>
    </form></article>` : ''}
    <article class="card"><div class="table-wrap"><table class="table"><thead><tr><th>Mã</th><th>Tên</th><th>Nhóm</th><th>Đơn vị</th><th>Giới hạn vật lý</th><th>Mô tả</th></tr></thead>
    <tbody>${rows || '<tr><td colspan="6" class="empty">Danh mục trống</td></tr>'}</tbody></table></div></article>`;
}

async function renderSystemStatus() {
  const [{ data: status }, { data: health }] = await Promise.all([api('/system/status'), api('/health', { public: true })]);
  const counts = status.counts;
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>Trạng thái hệ thống</h1><p class="muted">Backend Java ${escapeHtml(status.server.java_version)} · ${escapeHtml(status.server.environment)}</p></div></div>
    <div class="grid-3">
      <article class="stat stat-ok"><div class="stat-label">Kết nối cơ sở dữ liệu</div><div class="stat-value">${escapeHtml(health.status)}</div></article>
      <article class="stat"><div class="stat-label">Schema nghiệp vụ</div><div class="stat-value">${status.database.domain_schemas}/16</div></article>
      <article class="stat"><div class="stat-label">Thời gian hoạt động</div><div class="stat-value">${numberText(status.server.uptime_seconds, 0)} <span class="stat-unit">giây</span></div></article>
    </div>
    <article class="card"><h2 class="card-head">Cơ sở dữ liệu</h2><dl class="kv">
      <dt>Tên</dt><dd>${escapeHtml(status.database.name)}</dd><dt>Kích thước</dt><dd>${numberText(Number(status.database.size_bytes) / (1024 * 1024))} MB</dd>
      <dt>Máy chủ</dt><dd>${escapeHtml(status.database.version)}</dd><dt>Thời điểm máy chủ</dt><dd>${dateText(status.database.server_time)}</dd>
    </dl></article>
    <article class="card"><h2 class="card-head">Số liệu trong 24 giờ</h2><dl class="kv">
      <dt>Người dùng</dt><dd>${counts.users} (${counts.active_users} đang hoạt động)</dd>
      <dt>API keys hoạt động</dt><dd>${counts.active_api_keys}</dd><dt>Thay đổi dữ liệu</dt><dd>${counts.changes_24h}</dd>
      <dt>Đăng nhập thất bại</dt><dd>${counts.failed_logins_24h}</dd>
    </dl></article>
    <article class="card"><h2 class="card-head">Migrations đã áp dụng</h2>
      <ul class="steps">${status.migrations.map((migration) => `<li><code>${escapeHtml(migration.filename)}</code> · ${dateText(migration.applied_at)}</li>`).join('') || '<li>Chưa có migration bổ sung.</li>'}</ul>
    </article>`;
}

async function renderAccount() {
  const { data: user } = await api('/auth/me');
  return `<div id="notice" hidden></div><div class="page-header"><div><h1>Tài khoản của tôi</h1><p class="muted">Thông tin cá nhân và bảo mật.</p></div></div>
    <article class="card"><dl class="kv"><dt>Username</dt><dd>${escapeHtml(user.username)}</dd><dt>Email</dt><dd>${escapeHtml(user.email)}</dd>
      <dt>Họ tên</dt><dd>${escapeHtml(user.fullName)}</dd><dt>Vai trò</dt><dd>${escapeHtml(user.roles.join(', '))}</dd>
      <dt>Quyền</dt><dd>${user.permissions.map((permission) => `<span class="badge">${escapeHtml(permission)}</span>`).join(' ')}</dd></dl>
    </article>
    <article class="card"><h2 class="card-head">Đổi mật khẩu</h2><form id="change-password-form" class="form form-inline">
      <label class="field"><span class="field-label">Mật khẩu hiện tại</span><input name="currentPassword" type="password" required autocomplete="current-password"></label>
      <label class="field"><span class="field-label">Mật khẩu mới (ít nhất 8 ký tự, có chữ và số)</span><input name="newPassword" type="password" required minlength="8" maxlength="72" autocomplete="new-password"></label>
      <button class="btn btn-primary" type="submit">Đổi mật khẩu</button>
    </form></article>`;
}

function selectedValues(form, name) {
  return [...form.querySelector(`[name="${name}"]`).selectedOptions].map((option) => option.value);
}

function formValues(form) {
  return Object.fromEntries(new FormData(form).entries());
}

root.addEventListener('click', async (event) => {
  const pageLink = event.target.closest('[data-page]');
  if (pageLink) {
    event.preventDefault();
    const pageId = pageLink.dataset.page;
    if (location.hash !== `#${pageId}`) history.pushState(null, '', `#${pageId}`);
    await navigate(pageId);
    return;
  }

  const button = event.target.closest('[data-action]');
  if (!button) return;
  const action = button.dataset.action;
  try {
    if (action === 'logout') {
      clearSession();
      renderLogin();
    } else if (action === 'users-page') {
      state.userPage = Number(button.dataset.page) || 1;
      await navigate('users');
    } else if (action === 'edit-user') {
      state.editingUserId = button.dataset.id;
      await navigate('users');
    } else if (action === 'close-user-edit') {
      state.editingUserId = null;
      await navigate('users');
    } else if (action === 'reset-user-password') {
      const username = button.dataset.name || 'người dùng này';
      if (window.confirm(`Tạo mật khẩu tạm mới cho ${username}? Mật khẩu hiện tại sẽ không còn dùng được.`)) {
        const { data } = await api(`/users/${encodeURIComponent(button.dataset.id)}/reset-password`, { method: 'POST' });
        state.resetPassword = data.temporary_password ? {
          username,
          password: data.temporary_password,
          warning: data.warning || 'Hãy lưu mật khẩu và gửi an toàn cho người dùng.',
        } : null;
        await navigate('users');
        if (!state.resetPassword) notice('Đã đặt lại mật khẩu.', 'success');
      }
    } else if (action === 'dismiss-reset-password') {
      state.resetPassword = null;
      await navigate('users');
    } else if (action === 'edit-organization') {
      state.editingOrganizationId = button.dataset.id;
      await navigate('organizations');
    } else if (action === 'close-organization-edit') {
      state.editingOrganizationId = null;
      await navigate('organizations');
    } else if (action === 'delete-user') {
      const username = button.dataset.name || 'người dùng này';
      if (window.confirm(`Xóa vĩnh viễn tài khoản ${username}? Thao tác này không thể hoàn tác.`)) {
        await api(`/users/${encodeURIComponent(button.dataset.id)}`, { method: 'DELETE' });
        await navigate('users');
        notice('Đã xóa tài khoản.', 'success');
      }
    } else if (action === 'select-role') {
      state.roleId = button.dataset.id;
      await navigate('roles');
    } else if (action === 'revoke-key') {
      if (window.confirm('Thu hồi API key này? Thiết bị đang sử dụng sẽ không thể xác thực.')) {
        await api(`/api-keys/${encodeURIComponent(button.dataset.id)}/revoke`, { method: 'POST' });
        await navigate('api-keys');
      }
    } else if (action === 'dismiss-key') {
      state.generatedKey = null;
      await navigate('api-keys');
    } else if (action === 'monitor-sensor') {
      state.readingFilters.node_id = '';
      state.readingFilters.sensor_id = button.dataset.id;
      history.pushState(null, '', '#monitoring');
      await navigate('monitoring');
    } else if (action === 'monitor-node') {
      state.readingFilters.node_id = button.dataset.nodeId;
      state.readingFilters.sensor_id = '';
      history.pushState(null, '', '#monitoring');
      await navigate('monitoring');
    } else if (action.startsWith('tv3-')) {
      await handleTv3Action(button, api, () => navigate(state.page), notice);
    } else if (action.startsWith('tv4-')) {
      await handleTv4Action(button, api, () => navigate(state.page), notice, state.page);
    } else if (action.startsWith('tv5-')) {
      await handleTv5Action(button, api, () => navigate(state.page), notice);
    } else if (action.startsWith('tv6-')) {
      await handleTv6Action(button, api, () => navigate(state.page), notice);
    } else if (action === 'refresh-page') {
      await navigate(state.page);
    }
  } catch (error) {
    notice(error.message);
  }
});

window.addEventListener('popstate', () => {
  const pageId = location.hash.slice(1);
  if (pageId && pageId !== state.page) navigate(pageId);
});

root.addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.target;
  try {
    if (form.id === 'login-form') {
      const input = formValues(form);
      const { data } = await api('/auth/login', { method: 'POST', body: input, public: true }, false);
      setSession(data);
      state.page = 'dashboard';
      await navigate('dashboard');
    } else if (form.id === 'user-filter') {
      const input = formValues(form);
      state.userQuery = String(input.q || '').trim();
      state.userActive = input.active || '';
      state.userRole = input.role || '';
      state.userPage = 1;
      await navigate('users');
    } else if (form.id === 'reading-filter') {
      const input = formValues(form);
      state.readingFilters = {
        node_id: input.node_id || '',
        sensor_id: input.sensor_id || '',
        plot_id: input.plot_id || '',
        from: input.from || '',
        to: input.to || '',
        limit: input.limit || '100',
      };
      await navigate('monitoring');
    } else if (form.id === 'create-user-form') {
      const input = formValues(form);
      const body = {
        username: input.username,
        email: input.email,
        full_name: input.full_name,
        password: input.password,
        role_codes: selectedValues(form, 'role_codes'),
      };
      if (input.organization_id) body.organization_id = input.organization_id;
      await api('/users', { method: 'POST', body });
      await navigate('users');
      notice('Đã tạo người dùng.', 'success');
    } else if (form.id === 'edit-user-form') {
      const input = formValues(form);
      const body = {
        full_name: input.full_name,
        email: input.email,
        organization_id: input.organization_id || null,
      };
      if (state.editingUserId !== state.user.id) {
        body.role_codes = selectedValues(form, 'role_codes');
      }
      await api(`/users/${encodeURIComponent(state.editingUserId)}`, { method: 'PATCH', body });
      state.editingUserId = null;
      await navigate('users');
      notice('Đã cập nhật người dùng.', 'success');
    } else if (form.id === 'create-organization-form') {
      const input = formValues(form);
      await api('/organizations', {
        method: 'POST',
        body: { code: input.code, name: input.name, org_type: input.org_type },
      });
      await navigate('organizations');
      notice('Đã tạo tổ chức.', 'success');
    } else if (form.id === 'edit-organization-form') {
      const input = formValues(form);
      await api(`/organizations/${encodeURIComponent(state.editingOrganizationId)}`, {
        method: 'PATCH',
        body: { name: input.name, org_type: input.org_type },
      });
      state.editingOrganizationId = null;
      await navigate('organizations');
      notice('Đã cập nhật tổ chức.', 'success');
    } else if (form.id === 'permissions-form') {
      const codes = [...form.querySelectorAll('input[name="permission_codes"]:checked')].map((input) => input.value);
      await api(`/roles/${encodeURIComponent(state.roleId)}/permissions`, {
        method: 'PUT', body: { permission_codes: codes },
      });
      await navigate('roles');
      notice('Đã cập nhật quyền.', 'success');
    } else if (form.id === 'create-key-form') {
      const input = formValues(form);
      const expiresInDays = input.expiresInDays ? Number(input.expiresInDays) : null;
      const { data } = await api('/api-keys', {
        method: 'POST',
        body: { label: input.label, scopes: selectedValues(form, 'scopes'), expiresInDays },
      });
      state.generatedKey = data.key;
      await navigate('api-keys');
    } else if (form.id === 'create-parameter-form') {
      const input = formValues(form);
      const body = {
        parameter_code: input.parameter_code,
        name_vi: input.name_vi,
        unit: input.unit,
        category: input.category,
        physical_min: input.physical_min === '' ? null : Number(input.physical_min),
        physical_max: input.physical_max === '' ? null : Number(input.physical_max),
      };
      await api('/ref/parameters', { method: 'POST', body });
      await navigate('ref');
      notice('Đã thêm chỉ tiêu.', 'success');
    } else if (form.id === 'change-password-form') {
      await api('/auth/change-password', { method: 'POST', body: formValues(form) });
      form.reset();
      notice('Đã đổi mật khẩu.', 'success');
    } else if (form.id.startsWith('tv3-')) {
      await handleTv3Submit(form, api, () => navigate(state.page), notice);
    } else if (form.id.startsWith('tv4-')) {
      await handleTv4Submit(form, api, () => navigate(state.page), notice, state.page);
    } else if (form.id.startsWith('tv5-')) {
      await handleTv5Submit(form, api, () => navigate(state.page), notice, state.user);
    } else if (form.id.startsWith('tv6-')) {
      await handleTv6Submit(form, api, () => navigate(state.page), notice, state.user);
    }
  } catch (error) {
    if (form.id === 'login-form') showLoginError(error.message);
    else notice(error.message);
  }
});

async function start() {
  if (!state.accessToken && !state.refreshToken) {
    renderLogin();
    return;
  }
  try {
    const { data } = await api('/auth/me');
    state.user = data;
    await navigate(state.page);
  } catch {
    clearSession();
    renderLogin();
  }
}

start();
