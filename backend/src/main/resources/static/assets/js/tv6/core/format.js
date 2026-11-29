// Hàm định dạng và kiểm tra quyền dùng chung cho các trang TV6.
export const html = (value) => String(value ?? '').replace(/[&<>"']/g, (character) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
})[character]);

export const numberText = (value, digits = 2) => value == null
  ? '—'
  : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: digits });

export const dateText = (value) => value
  ? new Date(value).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })
  : '—';

export function percent(value) {
  return value == null ? '—' : `${numberText(Number(value) * 100)}%`;
}

export function hasPermission(user, permission) {
  return Array.isArray(user?.permissions) && user.permissions.includes(permission);
}

export const listOf = (response) => (Array.isArray(response?.data) ? response.data : []);
