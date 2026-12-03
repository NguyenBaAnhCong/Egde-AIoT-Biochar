// Màn hình 11 — Quản lý triển khai OTA.
import { createOtaApi } from '../api/ota-api.js';
import { badge, stat, table } from '../components/ui.js';
import { dateText, hasPermission, html, listOf, numberText } from '../core/format.js';
import { state } from '../core/state.js';

export async function renderOtaPage(http, user) {
  const api = createOtaApi(http);
  const [packageResponse, deploymentResponse, kpiResponse] = await Promise.all([
    api.getPackages(),
    api.getDeployments(),
    api.getKpis(),
  ]);
  const packages = listOf(packageResponse);
  const deployments = listOf(deploymentResponse);
  const kpis = listOf(kpiResponse);
  const selectedDeployment = deployments.find((item) => item.deployment_id === state.selectedDeploymentId)
    || deployments[0];
  if (selectedDeployment) state.selectedDeploymentId = selectedDeployment.deployment_id;
  let detail = null;
  if (selectedDeployment) {
    const response = await api.getDeployment(selectedDeployment.deployment_id);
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

export async function handleOtaAction(button, http, navigate, notice) {
  const api = createOtaApi(http);
  const action = button.dataset.action;
  if (action === 'tv6-select-deployment') {
    state.selectedDeploymentId = button.dataset.id;
    await navigate();
    return true;
  }
  if (action === 'tv6-package-release' || action === 'tv6-package-revoke') {
    const release = action.endsWith('release');
    await (release ? api.releasePackage(button.dataset.id) : api.revokePackage(button.dataset.id));
    await navigate();
    notice(release ? 'Đã phát hành gói OTA.' : 'Đã thu hồi gói OTA.', 'success');
    return true;
  }
  if (action === 'tv6-rollback') {
    const reason = window.prompt('Lý do rollback:');
    if (reason?.trim()) {
      await api.rollback(button.dataset.id, reason.trim());
      await navigate();
      notice('Đã ghi nhận rollback.', 'success');
    }
    return true;
  }
  return false;
}

export async function handleOtaSubmit(form, http, navigate, notice) {
  const api = createOtaApi(http);
  const values = Object.fromEntries(new FormData(form).entries());
  if (form.id === 'tv6-package-create') {
    await api.createPackage({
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
    });
    form.reset();
    await navigate();
    notice('Đã tạo gói OTA ở trạng thái DRAFT.', 'success');
    return true;
  }
  if (form.id === 'tv6-deployment-create') {
    await api.createDeployment({
      package_id: values.package_id,
      gateway_code: values.gateway_code.trim(),
      node_id: values.node_id.trim() || null,
    });
    form.reset();
    await navigate();
    notice('Đã tạo đợt triển khai PENDING.', 'success');
    return true;
  }
  return false;
}
