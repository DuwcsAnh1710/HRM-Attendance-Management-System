/* global figma */

const C = {
  primary: '#1D4ED8', navy: '#1E3A8A', soft: '#DBEAFE',
  ink: '#0F172A', muted: '#64748B', border: '#E2E8F0',
  bg: '#F8FAFC', white: '#FFFFFF', green: '#15803D', greenBg: '#DCFCE7',
  amber: '#B45309', amberBg: '#FEF3C7', red: '#B91C1C', redBg: '#FEE2E2',
};
const W = 412;
const H = 892;
const fonts = Object.fromEntries(['Regular', 'Medium', 'Semi Bold', 'Bold']
  .map(style => [style, { family: 'Inter', style }]));
const screens = new Map();
const links = [];
let primaryButton;
let secondaryButton;

function paint(hex) {
  const n = Number.parseInt(hex.slice(1), 16);
  return [{ type: 'SOLID', color: { r: (n >> 16) / 255, g: ((n >> 8) & 255) / 255, b: (n & 255) / 255 } }];
}

function place(parent, node, x, y, w, h) {
  parent.appendChild(node);
  node.x = x;
  node.y = y;
  if (w && h) node.resize(w, h);
  return node;
}

function frame(parent, name, x, y, w, h, fill, radius = 0, border = null) {
  const node = place(parent, figma.createFrame(), x, y, w, h);
  node.name = name;
  node.fills = fill ? paint(fill) : [];
  node.cornerRadius = radius;
  if (border) node.strokes = paint(border);
  node.clipsContent = false;
  return node;
}

function text(parent, value, x, y, w, size = 14, color = C.ink, weight = 'Regular', align = 'LEFT') {
  const node = place(parent, figma.createText(), x, y);
  node.name = value.replace(/\n/g, ' ');
  node.fontName = fonts[weight];
  node.fontSize = size;
  node.lineHeight = { unit: 'PIXELS', value: Math.ceil(size * 1.4) };
  node.fills = paint(color);
  node.textAlignHorizontal = align;
  node.textAutoResize = 'HEIGHT';
  node.resize(w, size * 2);
  node.characters = value;
  return node;
}

const mark = {
  back: 'M 15 5 L 8 12 L 15 19',
  next: 'M 9 5 L 16 12 L 9 19',
  user: 'M 8 8 C 8 3 16 3 16 8 C 16 13 8 13 8 8 Z M 4 21 L 4 19 C 4 14 20 14 20 19 L 20 21',
  home: 'M 3 11 L 12 3 L 21 11 L 21 21 L 15 21 L 15 14 L 9 14 L 9 21 L 3 21 Z',
  shifts: 'M 5 5 L 19 5 L 19 21 L 5 21 Z M 5 10 L 19 10 M 8 3 L 8 7 M 16 3 L 16 7 M 8 14 L 10 14 M 14 14 L 16 14 M 8 17 L 10 17',
  history: 'M 4 9 C 8 0 20 4 20 12 C 20 21 8 24 4 15 M 4 5 L 4 9 L 8 9 M 12 7 L 12 12 L 15 14',
  leave: 'M 6 3 L 15 3 L 19 7 L 19 21 L 6 21 Z M 14 3 L 14 8 L 19 8 M 9 12 L 16 12 M 9 16 L 16 16',
  check: 'M 5 12 L 10 17 L 19 7',
  gps: 'M 12 22 C 9 18 5 14 5 10 C 5 1 19 1 19 10 C 19 14 15 18 12 22 Z M 10 10 C 10 7 14 7 14 10 C 14 13 10 13 10 10 Z',
  face: 'M 3 8 L 3 3 L 8 3 M 16 3 L 21 3 L 21 8 M 21 16 L 21 21 L 16 21 M 8 21 L 3 21 L 3 16 M 8 10 L 8 11 M 16 10 L 16 11 M 9 15 Q 12 18 15 15',
  nfc: 'M 4 20 L 4 4 L 20 20 L 20 4 M 8 14 L 8 9 L 16 17 L 16 10',
  flash: 'M 13 2 L 5 14 L 11 14 L 10 22 L 19 10 L 13 10 Z',
  lock: 'M 6 10 L 18 10 L 18 21 L 6 21 Z M 9 10 L 9 7 C 9 3 15 3 15 7 L 15 10',
};

function icon(parent, name, x, y, size, color = C.primary) {
  const node = figma.createVector();
  node.name = 'Icon / ' + name;
  node.vectorPaths = [{ windingRule: 'NONE', data: mark[name] }];
  node.fills = [];
  node.strokes = paint(color);
  node.strokeWeight = 1.8;
  node.strokeCap = 'ROUND';
  node.strokeJoin = 'ROUND';
  return place(parent, node, x, y, size, size);
}

function hit(node, target) {
  if (target) links.push([node, target]);
  return node;
}

function buttonMaster(page, name, y, solid) {
  const node = place(page, figma.createComponent(), 0, y, 364, 52);
  node.name = name;
  node.cornerRadius = 12;
  node.fills = paint(solid ? C.primary : C.white);
  if (!solid) node.strokes = paint(C.border);
  text(node, 'Nhãn nút', 12, 15, 340, 15, solid ? C.white : C.navy, 'Semi Bold', 'CENTER');
  return node;
}

function button(parent, label, y, target, solid = true) {
  const node = place(parent, (solid ? primaryButton : secondaryButton).createInstance(), 24, y);
  node.name = label;
  node.findOne(child => child.type === 'TEXT').characters = label;
  return hit(node, target);
}

function badge(parent, label, x, y, w, color = C.green, background = C.greenBg) {
  const node = frame(parent, label, x, y, w, 28, background, 14);
  text(node, label, 5, 5, w - 10, 12, color, 'Semi Bold', 'CENTER');
  return node;
}

function card(parent, name, y, h, fill = C.white) {
  return frame(parent, name, 24, y, 364, h, fill, 16, fill === C.white ? C.border : null);
}

function field(parent, label, value, y) {
  text(parent, label, 24, y, 364, 13, C.ink, 'Semi Bold');
  const node = frame(parent, label, 24, y + 24, 364, 52, C.white, 12, C.border);
  text(node, value, 14, 15, 336, 15, C.muted);
}

function row(parent, name, detail, y, symbol, target, tone = C.primary) {
  const node = card(parent, name, y, 76);
  frame(node, 'Icon background', 14, 17, 42, 42, C.soft, 12);
  icon(node, symbol, 25, 28, 20, tone);
  text(node, name, 68, 15, 250, 15, C.ink, 'Semi Bold');
  text(node, detail, 68, 39, 250, 12, C.muted);
  if (target) icon(node, 'next', 333, 30, 12, C.muted);
  return hit(node, target);
}

const nav = [
  ['Trang chủ', 'home', 'dashboard'], ['Lịch ca', 'shifts', 'shifts'],
  ['Chấm công', 'history', 'history'], ['Nghỉ phép', 'leave', 'leave'],
];

function screen(page, key, title, x, y, { back, tab, blank = false, camera = false } = {}) {
  const node = frame(page, title, x, y, W, H, camera ? '#111827' : C.bg, 22, C.border);
  node.clipsContent = true;
  screens.set(key, node);
  frame(node, 'Thanh trạng thái Android', 0, 0, W, 32, camera ? '#111827' : C.white);
  text(node, '9:41', 25, 8, 60, 12, camera ? C.white : C.ink, 'Semi Bold');
  [3, 6, 9].forEach((height, index) => frame(node, 'Sóng', 333 + index * 5, 18 - height, 3, height, camera ? C.white : C.ink, 1));
  frame(node, 'Pin', 358, 9, 23, 10, camera ? C.white : C.ink, 3);
  if (!blank) {
    const bar = frame(node, 'App bar', 0, 32, W, 60, camera ? '#111827' : C.white);
    text(bar, title, back ? 56 : 24, 16, back ? 300 : 318, 18, camera ? C.white : C.ink, 'Bold');
    if (back) {
      const item = frame(bar, 'Quay lại', 12, 10, 40, 40);
      icon(item, 'back', 12, 10, 14, camera ? C.white : C.ink);
      hit(item, back);
    }
    if (tab !== undefined) {
      const profile = frame(bar, 'Hồ sơ & Cài đặt', 351, 9, 42, 42, C.soft, 21);
      icon(profile, 'user', 11, 11, 20, C.navy);
      hit(profile, 'profile');
    }
  }
  if (tab !== undefined) {
    const bottom = frame(node, 'Thanh điều hướng', 0, 802, W, 90, C.white);
    frame(bottom, 'Đường phân cách', 0, 0, W, 1, C.border);
    nav.forEach(([label, symbol, target], index) => {
      const item = frame(bottom, label, index * 103, 4, 103, 63);
      if (index === tab) frame(item, 'Đang chọn', 22, 3, 59, 31, C.soft, 16);
      icon(item, symbol, 42, 8, 19, index === tab ? C.navy : C.muted);
      text(item, label, 4, 38, 95, 12, index === tab ? C.navy : C.muted, 'Medium', 'CENTER');
      hit(item, target);
    });
  }
  frame(node, 'Cử chỉ Android', 157, 879, 98, 4, camera ? C.white : C.ink, 2);
  return node;
}

function heading(parent, title, detail, y = 118) {
  text(parent, title, 24, y, 364, 24, C.ink, 'Bold');
  if (detail) text(parent, detail, 24, y + 39, 364, 14, C.muted);
}

function stepper(parent, active) {
  ['Quét MRZ', 'Đọc NFC', 'Xác nhận'].forEach((label, index) => {
    const step = frame(parent, label, 24 + index * 123, 114, 118, 62, index === active ? C.soft : C.white, 12, C.border);
    text(step, String(index + 1), 6, 8, 106, 15, index === active ? C.navy : C.muted, 'Bold', 'CENTER');
    text(step, label, 6, 34, 106, 12, index === active ? C.navy : C.muted, 'Medium', 'CENTER');
  });
}

function splashAndWork(make) {
  let s = make('splash', 'Khởi động', { blank: true });
  const logo = frame(s, 'HRMS', 162, 330, 88, 88, C.primary, 24);
  icon(logo, 'user', 25, 24, 38, C.white);
  text(s, 'HRMS Mobile', 24, 441, 364, 28, C.ink, 'Bold', 'CENTER');
  text(s, 'Quản lý nhân sự & chấm công', 24, 490, 364, 14, C.muted, 'Regular', 'CENTER');
  links.push([s, 'login', 'AFTER_TIMEOUT']);

  s = make('login', 'Đăng nhập', { blank: true });
  const brand = frame(s, 'HRMS', 24, 92, 58, 58, C.soft, 16);
  icon(brand, 'user', 17, 16, 24);
  heading(s, 'HRMS Mobile', 'Đăng nhập để truy cập hồ sơ và chấm công.', 170);
  field(s, 'Email', 'nhanvien@example.com', 267);
  field(s, 'Mật khẩu', '••••••••', 363);
  button(s, 'Đăng nhập', 467, 'dashboard');

  s = make('dashboard', 'Trang chủ', { tab: 0 });
  const hero = card(s, 'Thông tin nhân viên', 115, 111, C.primary);
  text(hero, 'Xin chào,', 18, 15, 320, 13, C.soft);
  text(hero, 'Nguyễn Minh An', 18, 35, 320, 23, C.white, 'Bold');
  text(hero, 'NV‑DEMO · Nhân viên', 18, 73, 320, 13, C.soft);
  const today = card(s, 'Chấm công hôm nay', 244, 203);
  text(today, 'Chấm công hôm nay', 16, 15, 328, 16, C.ink, 'Bold');
  badge(today, 'Chưa vào ca', 16, 48, 104, C.amber, C.amberBg);
  text(today, 'Ca hành chính · 08:00–17:00', 16, 87, 328, 13, C.muted);
  text(today, 'Giờ vào  —                 Giờ ra  —', 16, 124, 328, 14, C.ink, 'Semi Bold');
  button(s, 'Chấm công vào', 464, 'punch');
  text(s, 'Thống kê tháng hiện tại', 24, 548, 364, 17, C.ink, 'Bold');
  [['16', 'Ngày công'], ['1', 'Đi muộn'], ['128 giờ', 'Tổng giờ làm'], ['1', 'Đơn chờ duyệt']].forEach(([value, label], index) => {
    const tile = frame(s, label, 24 + (index % 2) * 185, 584 + Math.floor(index / 2) * 86, 178, 74, C.white, 14, C.border);
    text(tile, value, 12, 10, 154, 19, C.navy, 'Bold');
    text(tile, label, 12, 42, 154, 12, C.muted);
  });

  s = make('shifts', 'Lịch ca làm việc', { tab: 1 });
  const week = card(s, 'Chọn khoảng thời gian', 115, 62);
  icon(week, 'back', 16, 23, 12);
  text(week, '07/12 – 13/12/2026', 44, 20, 276, 15, C.ink, 'Bold', 'CENTER');
  icon(week, 'next', 336, 23, 12);
  [['Thứ Hai, 07/12', 'Ca hành chính · 08:00–17:00'], ['Thứ Ba, 08/12', 'Ca hành chính · 08:00–17:00'],
    ['Thứ Tư, 09/12', 'Ca hành chính · 08:00–17:00']].forEach(([day, shift], i) => row(s, day, shift, 198 + i * 96, 'shifts'));

  s = make('history', 'Lịch sử chấm công', { tab: 2 });
  text(s, 'Lịch sử chấm công tháng này', 24, 116, 364, 17, C.ink, 'Bold');
  [['08/12/2026', 'Giờ vào 08:01 · Giờ ra 17:02'], ['07/12/2026', 'Giờ vào 07:57 · Giờ ra 17:08'],
    ['04/12/2026', 'Giờ vào 08:04 · Giờ ra —']].forEach(([day, status], i) => row(s, day, status, 152 + i * 90, 'history', i === 2 ? 'adjustment' : null));
  text(s, 'Yêu cầu điều chỉnh công của tôi', 24, 452, 364, 17, C.ink, 'Bold');
  row(s, 'Bổ sung giờ ra', '04/12/2026 · Chờ duyệt', 490, 'leave');
}

function attendance(make) {
  let s = make('punch', 'Chấm công vào', { back: 'dashboard' });
  heading(s, 'Xác nhận chấm công', 'Dùng vị trí và ảnh khuôn mặt theo chính sách.');
  const rules = card(s, 'Chính sách chấm công', 206, 114);
  text(rules, 'Chính sách chấm công', 16, 14, 332, 16, C.ink, 'Bold');
  badge(rules, 'Bắt buộc GPS', 16, 58, 130, C.navy, C.soft);
  badge(rules, 'Bắt buộc Face ID', 155, 58, 168, C.navy, C.soft);
  row(s, 'Đã lấy vị trí', 'Độ chính xác GPS: 13,9 m', 338, 'gps');
  button(s, 'Chấm công vào', 778, 'face');

  s = make('face', 'Chụp ảnh khuôn mặt', { back: 'punch', camera: true });
  const preview = card(s, 'Khung camera', 123, 615, '#1E293B');
  const oval = place(preview, figma.createEllipse(), 60, 100, 244, 318);
  oval.fills = [];
  oval.strokes = paint(C.white);
  oval.strokeWeight = 2;
  icon(preview, 'face', 154, 229, 56, C.soft);
  text(preview, 'Căn khuôn mặt vào giữa khung', 22, 483, 320, 14, C.white, 'Medium', 'CENTER');
  button(s, 'Chụp ảnh', 769, 'punchResult');

  s = make('punchResult', 'Chấm công vào · Thành công', { back: 'dashboard' });
  const success = card(s, 'Kết quả chấm công', 140, 220, C.greenBg);
  icon(success, 'check', 168, 26, 28, C.green);
  text(success, 'Chấm công thành công', 16, 79, 332, 23, C.green, 'Bold', 'CENTER');
  text(success, '08:01 · 09/12/2026\nVị trí và khuôn mặt đã được kiểm tra.', 16, 132, 332, 14, C.green, 'Regular', 'CENTER');
  button(s, 'Quay về Trang chủ', 385, 'dashboard');

  s = make('adjustment', 'Điều chỉnh công', { back: 'history' });
  heading(s, 'Điều chỉnh công 04/12/2026', 'Bổ sung thông tin chấm công cho ngày làm việc.');
  field(s, 'Giờ vào đề nghị', '08:04', 216);
  field(s, 'Giờ ra đề nghị', '17:05', 309);
  field(s, 'Lý do', 'Bổ sung giờ ra bị thiếu', 402);
  button(s, 'Gửi yêu cầu', 521, 'history');
}

function leaveAndProfile(make) {
  let s = make('leave', 'Nghỉ phép', { tab: 3 });
  text(s, 'Số dư ngày phép năm nay', 24, 116, 364, 17, C.ink, 'Bold');
  row(s, 'Nghỉ phép năm', 'Đã dùng 4 / Cấp 12 ngày · Còn 8', 149, 'leave');
  row(s, 'Nghỉ ốm', 'Đã dùng 1 / Cấp 5 ngày · Còn 4', 237, 'leave');
  text(s, 'Đơn nghỉ phép của tôi', 24, 339, 364, 17, C.ink, 'Bold');
  row(s, 'Nghỉ phép năm', '11/12/2026 · Chờ duyệt', 374, 'shifts');
  row(s, 'Nghỉ ốm', '01/12/2026 · Đã duyệt', 462, 'shifts');
  button(s, 'Xin nghỉ phép', 716, 'leaveRequest');

  s = make('leaveRequest', 'Xin nghỉ phép', { back: 'leave' });
  field(s, 'Loại nghỉ', 'Nghỉ phép năm', 122);
  field(s, 'Từ ngày', '11/12/2026', 218);
  field(s, 'Đến ngày', '11/12/2026', 314);
  field(s, 'Buổi nghỉ', 'Cả ngày', 410);
  field(s, 'Lý do', 'Việc cá nhân', 506);
  button(s, 'Gửi đơn', 617, 'leave');

  s = make('profile', 'Hồ sơ & Cài đặt', { back: 'dashboard' });
  const person = card(s, 'Hồ sơ nhân viên', 114, 203);
  text(person, 'Nguyễn Minh An', 16, 16, 332, 20, C.ink, 'Bold');
  [['Mã nhân viên', 'NV‑DEMO'], ['Email', 'nhanvien@example.com'], ['Phòng ban', 'Công nghệ thông tin'], ['Chức vụ', 'Nhân viên']].forEach(([label, value], i) => {
    text(person, label, 16, 58 + i * 31, 115, 12, C.muted);
    text(person, value, 129, 57 + i * 31, 219, 13, C.ink, 'Medium');
  });
  row(s, 'Cập nhật CCCD qua NFC', 'Chưa xác thực', 335, 'nfc', 'mrz');
  row(s, 'Sinh trắc học khuôn mặt', 'Đã đồng ý · Hồ sơ đang hoạt động', 423, 'face', 'biometric');
  row(s, 'Đổi mật khẩu', 'Cài đặt tài khoản', 511, 'lock');
  button(s, 'Đăng xuất', 629, 'login', false);

  s = make('biometric', 'Sinh trắc học khuôn mặt', { back: 'profile' });
  heading(s, 'Quản lý sinh trắc học', 'Xem trạng thái đồng ý và hồ sơ khuôn mặt.');
  row(s, 'Đồng ý sử dụng dữ liệu', 'Đã ghi nhận', 206, 'check');
  row(s, 'Hồ sơ khuôn mặt', 'Đang hoạt động', 294, 'face');
  button(s, 'Đăng ký lại khuôn mặt', 402, 'enroll');
  button(s, 'Thu hồi đồng ý', 468, null, false);

  s = make('enroll', 'Đăng ký khuôn mặt', { back: 'biometric', camera: true });
  const preview = card(s, 'Camera đăng ký', 123, 615, '#1E293B');
  const oval = place(preview, figma.createEllipse(), 60, 100, 244, 318);
  oval.fills = [];
  oval.strokes = paint(C.white);
  oval.strokeWeight = 2;
  icon(preview, 'face', 154, 229, 56, C.soft);
  text(preview, 'Đặt khuôn mặt trong khung và giữ yên', 22, 478, 320, 14, C.white, 'Medium', 'CENTER');
  button(s, 'Chụp ảnh', 769, 'biometric');
}

function identity(make) {
  let s = make('mrz', 'Cập nhật CCCD qua NFC', { back: 'profile' });
  stepper(s, 0);
  heading(s, 'Đọc mã MRZ trên CCCD', 'Dùng camera hoặc nhập thông tin từ ba dòng ở mặt sau thẻ.', 200);
  button(s, 'Quét MRZ bằng camera', 317, 'mrzCamera');
  field(s, 'Số tài liệu MRZ', '•••••••••', 402);
  field(s, 'Ngày sinh', 'YYMMDD', 491);
  field(s, 'Ngày hết hạn', 'YYMMDD', 580);
  button(s, 'Tiếp tục sang bước NFC', 726, 'nfc', false);

  s = make('mrzCamera', 'Quét MRZ mặt sau CCCD', { back: 'mrz', camera: true });
  icon(s, 'flash', 368, 50, 19, C.white);
  const preview = card(s, 'Camera MRZ', 114, 595, '#334155');
  text(preview, 'Căn 3 dòng mã ở mặt sau CCCD\nvào khung dưới', 20, 53, 324, 15, C.white, 'Semi Bold', 'CENTER');
  const outline = frame(preview, 'Khung CCCD tỷ lệ 1,586', 26, 188, 312, 197, '#475569', 15, C.white);
  outline.strokeWeight = 2;
  const region = frame(outline, 'Vùng MRZ', 12, 124, 288, 60, '#566880', 8, '#FBBF24');
  region.dashPattern = [7, 5];
  [0, 1, 2].forEach(i => frame(region, 'Dòng MRZ minh họa', 19, 13 + i * 14, 250 - i * 10, 3, '#CBD5E1', 2));
  badge(preview, 'Đang căn thẻ', 115, 422, 134, C.amber, C.amberBg);
  button(s, 'Nhập tay MRZ', 730, 'mrz', false);
  button(s, 'Chụp thủ công', 794, 'nfc');
  hit(region, 'nfc');

  s = make('nfc', 'Cập nhật CCCD qua NFC', { back: 'mrz' });
  stepper(s, 1);
  heading(s, 'Áp thẻ CCCD vào NFC', 'Giữ thẻ sát mặt lưng điện thoại trong khi app đọc chip.', 205);
  const tap = card(s, 'Hướng dẫn áp thẻ', 319, 279, C.soft);
  const phone = frame(tap, 'Điện thoại', 108, 24, 148, 215, C.white, 22, '#93C5FD');
  const id = frame(phone, 'Thẻ CCCD', 20, 65, 110, 70, C.navy, 10);
  icon(id, 'nfc', 44, 23, 24, C.white);
  text(tap, 'Giữ thẻ yên', 16, 246, 332, 14, C.navy, 'Semi Bold', 'CENTER');
  button(s, 'Bắt đầu đọc NFC', 637, 'cccdReview');
  button(s, 'Quét / nhập lại MRZ', 703, 'mrz', false);

  s = make('cccdReview', 'Cập nhật CCCD qua NFC', { back: 'nfc' });
  stepper(s, 2);
  heading(s, 'Đối chiếu thông tin', 'Kiểm tra dữ liệu đọc từ chip trước khi lưu.', 205);
  const details = card(s, 'Thông tin đọc từ chip', 294, 288);
  [['Số CCCD', '•••• •••• 0042'], ['Họ và tên', 'Nguyễn Minh An'], ['Ngày sinh', '15/04/1997'],
    ['Giới tính', 'Nam'], ['Ngày hết hạn', '15/04/2037'], ['Quốc tịch', 'Việt Nam']].forEach(([label, value], i) => {
    text(details, label, 16, 18 + i * 44, 128, 13, C.muted);
    text(details, value, 149, 17 + i * 44, 197, 14, C.ink, 'Semi Bold');
  });
  button(s, 'Xác nhận cập nhật', 616, 'cccdSaved');
  button(s, 'Đọc lại thẻ', 681, 'nfc', false);

  s = make('cccdSaved', 'Hồ sơ & Cài đặt · Đã cập nhật', { back: 'dashboard' });
  const success = card(s, 'Dữ liệu đã lưu', 123, 152, C.greenBg);
  icon(success, 'check', 18, 37, 29, C.green);
  text(success, 'Đã cập nhật thông tin CCCD', 63, 31, 280, 18, C.green, 'Bold');
  text(success, 'Hồ sơ đã lưu thông tin vừa xác nhận.', 63, 75, 280, 14, C.green);
  row(s, 'Cập nhật CCCD qua NFC', '•••• •••• 0042 · Đã xác thực', 299, 'nfc', 'mrz');
  button(s, 'Quay về Trang chủ', 420, 'dashboard');
}

async function main() {
  await Promise.all(Object.values(fonts).map(font => figma.loadFontAsync(font)));
  const page = figma.createPage();
  page.name = 'HRMS Mobile · Thiết kế';
  await figma.setCurrentPageAsync(page);

  text(page, 'HRMS Mobile', 0, 0, 720, 42, C.ink, 'Bold');
  text(page, 'Màu sắc và thành phần · Android 412 × 892', 0, 68, 720, 16, C.muted);
  [C.primary, C.navy, C.ink, C.muted, C.bg, C.green, C.amber, C.red].forEach((color, i) => {
    frame(page, color, i * 112, 116, 96, 56, color, 10, C.border);
    text(page, color, i * 112, 183, 96, 13, C.muted);
  });
  primaryButton = buttonMaster(page, 'Button / Primary', 230, true);
  secondaryButton = buttonMaster(page, 'Button / Secondary', 301, false);

  const rows = [
    ['Đăng nhập và công việc hằng ngày', splashAndWork],
    ['Chấm công Face + GPS và điều chỉnh công', attendance],
    ['Nghỉ phép, hồ sơ và sinh trắc học', leaveAndProfile],
    ['CCCD · MRZ, NFC và xác nhận', identity],
  ];
  rows.forEach(([name, draw], rowIndex) => {
    const y = 421 + rowIndex * 1000;
    text(page, name, 0, y, 1150, 23, C.ink, 'Bold');
    let index = 0;
    draw((key, title, options) => screen(page, key, title, index++ * 448, y + 46, options));
  });

  for (const [node, target, trigger] of links) {
    const destination = screens.get(target);
    if (!destination) throw new Error('Missing prototype screen: ' + target);
    await node.setReactionsAsync([{
      trigger: trigger === 'AFTER_TIMEOUT' ? { type: trigger, timeout: 1 } : { type: 'ON_CLICK' },
      actions: [{ type: 'NODE', navigation: 'NAVIGATE', transition: null, destinationId: destination.id }],
    }]);
  }
  page.selection = [screens.get('splash')];
  figma.viewport.scrollAndZoomIntoView([screens.get('splash'), screens.get('login'), screens.get('dashboard')]);
  figma.closePlugin('Đã tạo ' + screens.size + ' màn hình HRMS Mobile.');
}

main().catch(error => figma.closePlugin('Không thể tạo bản thiết kế: ' + error.message));
