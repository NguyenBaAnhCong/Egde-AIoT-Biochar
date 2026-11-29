// Điểm vào TV6 (Embedded ML & OTA) cho app.js.
// Cấu trúc theo mẫu: pages/*.page.js → api/*-api.js → http (hàm api() của app.js),
// cùng core/ (trạng thái, định dạng) và components/ (bảng, nhãn, thống kê).
import { handleMlAction, handleMlSubmit, renderMlPage } from './tv6/pages/ml.page.js';
import { handleOtaAction, handleOtaSubmit, renderOtaPage } from './tv6/pages/ota.page.js';

export const tv6Pages = [
  { id: 'tv6-ml', title: 'Mô hình & suy luận', permission: 'ml.read', group: 'Edge AI', icon: '⌁' },
  { id: 'tv6-ota', title: 'Triển khai OTA', permission: 'ota.read', group: 'Edge AI', icon: '⇧' },
];

export async function renderTv6Page(pageId, api, user) {
  if (pageId === 'tv6-ml') return renderMlPage(api, user);
  if (pageId === 'tv6-ota') return renderOtaPage(api, user);
  return '<div class="card">Không tìm thấy trang TV6.</div>';
}

export async function handleTv6Action(button, api, navigate, notice) {
  if (await handleMlAction(button, api, navigate, notice)) return;
  await handleOtaAction(button, api, navigate, notice);
}

export async function handleTv6Submit(form, api, navigate, notice) {
  if (await handleMlSubmit(form, api, navigate, notice)) return;
  await handleOtaSubmit(form, api, navigate, notice);
}
