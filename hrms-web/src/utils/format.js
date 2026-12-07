const TZ = 'Asia/Ho_Chi_Minh';

function parseDate(value) {
  if (!value) return null;
  if (value instanceof Date) return value;
  if (/^\d{4}-\d{2}-\d{2}$/.test(String(value))) {
    const [y, m, d] = String(value).split('-').map(Number);
    return new Date(Date.UTC(y, m - 1, d, 12, 0, 0));
  }
  const dt = new Date(value);
  return Number.isNaN(dt.getTime()) ? null : dt;
}

export function formatDate(value) {
  const dt = parseDate(value);
  if (!dt) return '—';
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: TZ,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(dt);
}

export function formatDateDot(value = new Date()) {
  const dt = parseDate(value);
  if (!dt) return '—';
  const parts = new Intl.DateTimeFormat('vi-VN', {
    timeZone: TZ,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).formatToParts(dt);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  return `${map.day}.${map.month}.${map.year}`;
}

export function formatWeekdayBanner(value = new Date()) {
  const dt = parseDate(value);
  if (!dt) return '';
  const parts = new Intl.DateTimeFormat('vi-VN', {
    timeZone: TZ,
    weekday: 'long',
    day: '2-digit',
    month: '2-digit',
  }).formatToParts(dt);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  return `${map.weekday}, ${map.day} tháng ${map.month}`.toUpperCase();
}

export function formatLongDateTitle(value = new Date()) {
  const dt = parseDate(value);
  if (!dt) return '';
  const parts = new Intl.DateTimeFormat('vi-VN', {
    timeZone: TZ,
    weekday: 'long',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).formatToParts(dt);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  const weekday = map.weekday
    ? map.weekday.charAt(0).toUpperCase() + map.weekday.slice(1)
    : '';
  return `${weekday}, ${map.day}/${map.month}/${map.year}`;
}

export function formatTime(value) {
  if (!value) return '—';
  if (/^\d{2}:\d{2}(:\d{2})?$/.test(String(value))) {
    return String(value).slice(0, 5);
  }
  const dt = parseDate(value);
  if (!dt) return '—';
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: TZ,
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(dt);
}

export function formatDateTime(value) {
  const dt = parseDate(value);
  if (!dt) return '—';
  return `${formatTime(dt)}, ${formatDate(dt)}`;
}

export function formatDurationMinutes(minutes) {
  if (minutes == null || Number.isNaN(Number(minutes))) return '—';
  const total = Math.max(0, Math.round(Number(minutes)));
  const h = Math.floor(total / 60);
  const m = total % 60;
  return `${h} giờ ${String(m).padStart(2, '0')} phút`;
}

export function toIsoDate(value = new Date()) {
  const dt = parseDate(value);
  if (!dt) return '';
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: TZ,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(dt);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  return `${map.year}-${map.month}-${map.day}`;
}

export function startOfMonthIso(value = new Date()) {
  const iso = toIsoDate(value);
  return iso ? `${iso.slice(0, 8)}01` : '';
}

export function getGreeting(value = new Date()) {
  const hourStr = new Intl.DateTimeFormat('en-GB', {
    timeZone: TZ,
    hour: '2-digit',
    hour12: false,
  }).format(parseDate(value) || new Date());
  const hour = Number(hourStr);
  if (hour < 12) return 'Chào buổi sáng';
  if (hour < 18) return 'Chào buổi chiều';
  return 'Chào buổi tối';
}
