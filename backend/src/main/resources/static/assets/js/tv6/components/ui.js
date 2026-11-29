// Thành phần HTML dùng chung: nhãn trạng thái, bảng, ô thống kê.
import { html } from '../core/format.js';

export function badge(value) {
  const code = String(value ?? '').toUpperCase();
  const kind = ['ACTIVE', 'APPROVED', 'DEPLOYED', 'RELEASED', 'PASSED'].includes(code)
    ? 'badge-ok'
    : ['FAILED', 'REJECTED', 'REVOKED', 'ROLLBACK'].includes(code)
      ? 'badge-bad'
      : ['PENDING', 'DRAFT', 'TRAINED', 'DOWNLOADING', 'VERIFY'].includes(code)
        ? 'badge-warn' : 'badge-info';
  return `<span class="badge ${kind}">${html(value || '—')}</span>`;
}

export function table(headers, rows, empty) {
  return `<div class="table-wrap"><table class="table"><thead><tr>${headers.map((header) => `<th>${header}</th>`).join('')}</tr></thead>
    <tbody>${rows || `<tr><td class="empty muted" colspan="${headers.length}">${html(empty)}</td></tr>`}</tbody></table></div>`;
}

export function stat(label, value, note = '') {
  return `<article class="stat"><div class="stat-label">${html(label)}</div><div class="stat-value">${html(value)}</div>
    ${note ? `<div class="small muted">${html(note)}</div>` : ''}</article>`;
}
