const AdminPanel = (() => {
  function esc(val) {
    return String(val ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function stateBadge(state) {
    const map = {
      IDLE: ['Sẵn sàng', 'badge-ok'],
      AWAITING_PAYMENT: ['Chờ thanh toán', 'badge-warn'],
      DISPENSING: ['Đang đẩy dĩa', 'badge-info'],
      OUT_OF_STOCK: ['Hết hàng', 'badge-warn'],
      ERROR_JAMMED: ['Kẹt dĩa (Khóa)', 'badge-danger'],
      MAINTENANCE: ['Bảo trì', 'badge-info'],
      DISCONNECTED: ['Mất USB ESP32', 'badge-danger']
    };
    const [label, cls] = map[state] || [state || '-', 'badge-info'];
    return `<span class="badge ${cls}">${esc(label)}</span>`;
  }

  function mount(container, options = {}) {
    const isPcMode = Boolean(options.isPcMode);
    const onExitToKiosk = typeof options.onExitToKiosk === 'function' ? options.onExitToKiosk : null;

    let activeTab = 'overview';
    let dashboard = null;
    let envHours = 24;
    let envLogs = [];
    let ordersData = { todayRevenue: 0, todayOrders: 0, items: [] };
    let invLogs = [];
    let alertsData = { unreadCount: 0, items: [] };
    let networkInfo = null;
    let serialPorts = [];
    let payOsInfo = null;
    let wsUnsub = null;
    let mounted = true;

    async function loadDashboard() {
      dashboard = await ApiClient.get('/api/admin/dashboard', true);
    }

    async function loadTabDetails() {
      if (activeTab === 'inventory') {
        const [orders, logs] = await Promise.all([
          ApiClient.get('/api/admin/orders', true),
          ApiClient.get('/api/admin/inventory/logs', true)
        ]);
        ordersData = orders;
        invLogs = logs;
      } else if (activeTab === 'logs') {
        const [logs, alerts] = await Promise.all([
          ApiClient.get(`/api/admin/logs/environment?hours=${envHours}`, true),
          ApiClient.get('/api/admin/alerts', true)
        ]);
        envLogs = logs;
        alertsData = alerts;
      } else if (activeTab === 'system') {
        const [net, ports, payos] = await Promise.all([
          ApiClient.get('/api/admin/system/network', true),
          ApiClient.get('/api/admin/system/serial-ports', true),
          ApiClient.get('/api/admin/system/payos', true)
        ]);
        networkInfo = net;
        serialPorts = ports;
        payOsInfo = payos;
      }
    }

    async function refreshAll() {
      try {
        await loadDashboard();
        await loadTabDetails();
        render();
      } catch (err) {
        if (err.status === 401) {
          ApiClient.setToken('');
          renderLogin();
        } else {
          if (!dashboard) {
            renderLogin(err.message);
          } else {
            ApiClient.showToast(err.message);
          }
        }
      }
    }

    function subscribeWs() {
      if (wsUnsub) wsUnsub();
      wsUnsub = ApiClient.onWsEvent((evt) => {
        if (!mounted || !ApiClient.getToken() || !dashboard) return;
        if (evt.type === 'TELEMETRY_UPDATE' && evt.data) {
          dashboard.telemetry = evt.data;
          updateTelemetryNodes(evt.data);
        } else if (evt.type === 'MACHINE_STATE_CHANGED' && evt.data) {
          dashboard.state = evt.data.state;
          dashboard.currentStock = evt.data.currentStock;
          dashboard.hardwareConnected = evt.data.hardwareConnected;
          if (!evt.data.hardwareConnected) {
            dashboard.telemetry = null;
          }
          render();
        } else if (evt.type === 'ALERT_CREATED' && evt.data) {
          dashboard.unreadAlerts = (dashboard.unreadAlerts || 0) + 1;
          dashboard.alerts = [evt.data, ...(dashboard.alerts || [])].slice(0, 10);
          ApiClient.showToast('Cảnh báo mới: ' + evt.data.message);
          render();
        }
      });
    }

    function formatAmps(val) {
      return val != null ? Number(val).toFixed(2) + ' A' : 'Không có';
    }

    function formatLaserStatus(t, s) {
      if ((t && t.laserEnabled === false) || (!t && s && s.laserEnabled === false)) {
        return 'Đã tắt';
      }
      if (t && t.laserBlocked != null) {
        return t.laserBlocked ? 'Đang bị chắn' : 'Thông thoáng';
      }
      return 'Không có';
    }

    function updateTelemetryNodes(t) {
      const tempEl = container.querySelector('[data-live="temp"]');
      const humEl = container.querySelector('[data-live="humidity"]');
      const fanEl = container.querySelector('[data-live="fan"]');
      const laserEl = container.querySelector('[data-live="laser"]');
      const cur13El = container.querySelector('[data-live="cur13"]');
      const cur2El = container.querySelector('[data-live="cur2"]');
      const peak13El = container.querySelector('[data-live="peak13"]');
      const peak2El = container.querySelector('[data-live="peak2"]');
      const hasDht = t && t.temp != null && t.humidity != null;
      if (tempEl) tempEl.textContent = hasDht ? Number(t.temp).toFixed(1) + '°C' : 'Không có';
      if (humEl) humEl.textContent = hasDht ? Number(t.humidity).toFixed(1) + '%' : 'Không có';
      if (fanEl) fanEl.textContent = t ? `${t.fanMode} (${t.fanPwm}%)` : 'Không có';
      if (laserEl) laserEl.textContent = formatLaserStatus(t, dashboard ? dashboard.servo : null);
      if (cur13El) cur13El.textContent = formatAmps(t ? t.servo13CurrentA : null);
      if (cur2El) cur2El.textContent = formatAmps(t ? t.servo2CurrentA : null);
      if (peak13El) peak13El.textContent = formatAmps(t ? t.servo13PeakA : null);
      if (peak2El) peak2El.textContent = formatAmps(t ? t.servo2PeakA : null);
    }

    function renderLogin(errorMsg = '') {
      container.innerHTML = `
        <div class="login-wrapper">
          <div class="card login-card">
            <div style="display:flex;align-items:center;gap:12px;margin-bottom:14px;">
              <div class="brand-logo">🍉</div>
              <div>
                <h2 style="margin:0;">Quản Trị Máy Bán Hàng</h2>
                <div style="color:var(--muted);font-size:0.88rem;">${isPcMode ? 'Chế độ Quản trị PC' : 'Mobile Admin PWA'}</div>
              </div>
            </div>
            ${errorMsg ? `<div class="alert-banner" style="padding:10px 12px;margin-bottom:12px;">${esc(errorMsg)}</div>` : ''}
            <form id="admin-login-form">
              <div class="form-row">
                <label>Tên đăng nhập</label>
                <input id="login-user" type="text" value="admin" required autocomplete="username">
              </div>
              <div class="form-row">
                <label>Mật khẩu</label>
                <input id="login-pass" type="password" placeholder="Nhập mật khẩu..." required autocomplete="current-password">
              </div>
              <button type="submit" class="btn btn-primary" style="width:100%;">Đăng nhập</button>
            </form>
            ${isPcMode && onExitToKiosk ? `<button id="back-kiosk-btn" class="btn btn-outline" style="width:100%;margin-top:10px;">← Quay về màn hình Bán hàng</button>` : ''}
          </div>
        </div>
      `;

      const form = container.querySelector('#admin-login-form');
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const username = container.querySelector('#login-user').value.trim();
        const password = container.querySelector('#login-pass').value;
        try {
          const res = await ApiClient.post('/api/auth/login', { username, password }, false);
          ApiClient.setToken(res.token);
          subscribeWs();
          await refreshAll();
        } catch (err) {
          renderLogin(err.message);
        }
      });

      const backBtn = container.querySelector('#back-kiosk-btn');
      if (backBtn && onExitToKiosk) {
        backBtn.addEventListener('click', onExitToKiosk);
      }
    }

    function render() {
      if (!dashboard) return;
      const t = dashboard.telemetry || null;
      const p = dashboard.product;
      const c = dashboard.cooling;
      const s = dashboard.servo || {};
      const unread = dashboard.unreadAlerts || 0;
      const overTemp = t !== null && t.temp != null && Number(t.temp) > Number(c.alertTempMax);

      container.innerHTML = `
        <div class="admin-shell">
          <header class="admin-topbar">
            <div style="display:flex;align-items:center;gap:10px;">
              <div class="brand-logo" style="width:36px;height:36px;font-size:1.1rem;">🍉</div>
              <div>
                <strong>Fruit Vending Admin</strong>
                <div style="font-size:0.78rem;color:var(--muted);">
                  ${isPcMode ? 'PC Host' : 'Mobile Wi-Fi'} • ESP32: ${dashboard.hardwareConnected ? esc(dashboard.portInfo) : 'Chưa kết nối'}
                </div>
              </div>
            </div>
            <div style="display:flex;align-items:center;gap:8px;">
              ${stateBadge(dashboard.state)}
              ${isPcMode && onExitToKiosk ? `<button id="top-exit-kiosk" class="btn btn-secondary" style="min-height:38px;padding:6px 12px;">← Bán hàng</button>` : ''}
            </div>
          </header>

          <div class="admin-layout">
            <nav class="admin-nav">
              <button class="nav-item ${activeTab === 'overview' ? 'active' : ''}" data-tab="overview">Tổng quan</button>
              <button class="nav-item ${activeTab === 'cooling' ? 'active' : ''}" data-tab="cooling">Làm lạnh & Test</button>
              <button class="nav-item ${activeTab === 'inventory' ? 'active' : ''}" data-tab="inventory">Kho & Đơn hàng</button>
              <button class="nav-item ${activeTab === 'logs' ? 'active' : ''}" data-tab="logs">
                Log & Cảnh báo ${unread > 0 ? `<span class="badge badge-danger">${unread}</span>` : ''}
              </button>
              <button class="nav-item ${activeTab === 'system' ? 'active' : ''}" data-tab="system">Hệ thống</button>
            </nav>

            <main class="admin-content">
              ${(overTemp || dashboard.state === 'ERROR_JAMMED' || dashboard.state === 'DISCONNECTED') ? `
                <div class="alert-banner">
                  <div>
                    <strong>Cảnh báo hệ thống:</strong>
                    ${dashboard.state === 'ERROR_JAMMED' ? 'Máy đang bị kẹt dĩa và tạm khóa bán!' : ''}
                    ${dashboard.state === 'DISCONNECTED' ? 'Chưa kết nối USB tới ESP32 (vào tab Hệ thống để chọn cổng COM).' : ''}
                    ${overTemp ? `Nhiệt độ khoang (${Number(t.temp).toFixed(1)}°C) vượt ngưỡng ${c.alertTempMax}°C!` : ''}
                  </div>
                  ${dashboard.state === 'ERROR_JAMMED' ? `<button id="banner-clear-jam" class="btn btn-danger" style="min-height:36px;">Đã gỡ kẹt</button>` : ''}
                </div>
              ` : ''}

              ${renderTabBody(t, p, c, s, overTemp)}
            </main>
          </div>
        </div>
      `;

      bindTabEvents(c);
      if (activeTab === 'logs') {
        const canvas = container.querySelector('#env-chart-canvas');
        EnvChart.draw(canvas, envLogs, c.alertTempMax);
      }
    }

    function renderTabBody(t, p, c, s, overTemp) {
      if (activeTab === 'overview') {
        const hasTelemetry = t !== null;
        const hasDht = hasTelemetry && t.temp != null && t.humidity != null;
        return `
          <div class="grid-cards">
            <div class="card">
              <div class="stat-label">Nhiệt độ khoang (DHT22)</div>
              <div class="stat-value" data-live="temp" style="color:${overTemp ? 'var(--danger)' : hasDht ? 'var(--primary-dark)' : 'var(--muted)'}">
                ${hasDht ? Number(t.temp).toFixed(1) + '°C' : 'Không có'}
              </div>
              <div style="font-size:0.82rem;color:var(--muted);">Ngưỡng cảnh báo: &gt; ${c.alertTempMax}°C</div>
            </div>
            <div class="card">
              <div class="stat-label">Độ ẩm khoang</div>
              <div class="stat-value" data-live="humidity" style="color:${hasDht ? 'var(--text)' : 'var(--muted)'}">
                ${hasDht ? Number(t.humidity).toFixed(1) + '%' : 'Không có'}
              </div>
              <div style="font-size:0.82rem;color:var(--muted);">${hasDht ? 'Cập nhật mỗi 2 giây' : 'Chưa có dữ liệu DHT22'}</div>
            </div>
            <div class="card">
              <div class="stat-label">Quạt lồng sóc (PWM)</div>
              <div class="stat-value" data-live="fan" style="font-size:1.4rem;color:${hasTelemetry ? 'var(--text)' : 'var(--muted)'}">
                ${hasTelemetry ? `${esc(t.fanMode)} (${t.fanPwm}%)` : 'Không có'}
              </div>
              <div style="font-size:0.82rem;color:var(--muted);">Laser: <span data-live="laser">${formatLaserStatus(t, s)}</span></div>
            </div>
            <div class="card">
              <div class="stat-label">Dòng Servo (Rshunt 0.12Ω • LM358 11x)</div>
              <div style="margin-top:6px;font-size:0.92rem;">
                <div>S1+3 (GPIO8): <strong data-live="cur13">${formatAmps(hasTelemetry ? t.servo13CurrentA : null)}</strong>
                  <span style="color:var(--muted);font-size:0.8rem;">(Đỉnh: <span data-live="peak13">${formatAmps(hasTelemetry ? t.servo13PeakA : null)}</span>)</span>
                </div>
                <div style="margin-top:4px;">S2 (GPIO3): <strong data-live="cur2">${formatAmps(hasTelemetry ? t.servo2CurrentA : null)}</strong>
                  <span style="color:var(--muted);font-size:0.8rem;">(Đỉnh: <span data-live="peak2">${formatAmps(hasTelemetry ? t.servo2PeakA : null)}</span>)</span>
                </div>
              </div>
            </div>
            <div class="card">
              <div class="stat-label">Tồn kho / Doanh thu hôm nay</div>
              <div class="stat-value">${dashboard.currentStock}/${p.maxCapacity} dĩa</div>
              <div style="font-size:0.85rem;color:var(--primary-dark);font-weight:700;">
                ${ApiClient.formatVnd(dashboard.todayRevenue)} (${dashboard.todayOrders} đơn)
              </div>
            </div>
          </div>

          <div class="grid-2">
            <div class="card">
              <h3 style="margin-top:0;">Thao tác nhanh</h3>
              <div style="display:flex;flex-wrap:wrap;gap:10px;">
                <button class="btn btn-primary" id="ov-fill-max">Nạp đầy (${p.maxCapacity} dĩa)</button>
                <button class="btn btn-secondary" id="ov-ping">Ping ESP32</button>
                <button class="btn btn-warn" id="ov-toggle-maint">${dashboard.state === 'MAINTENANCE' ? 'Tắt Bảo trì' : 'Bật Bảo trì'}</button>
                ${dashboard.state === 'ERROR_JAMMED' ? `<button class="btn btn-danger" id="ov-clear-jam">Xác nhận đã gỡ kẹt</button>` : ''}
              </div>
            </div>
            <div class="card">
              <h3 style="margin-top:0;">Cảnh báo gần đây</h3>
              ${(dashboard.alerts || []).length === 0 ? '<p style="color:var(--muted);">Chưa có cảnh báo nào.</p>' : `
                <div style="display:flex;flex-direction:column;gap:8px;max-height:220px;overflow-y:auto;">
                  ${dashboard.alerts.slice(0, 5).map(a => `
                    <div style="padding:8px 10px;border-radius:10px;background:${a.acknowledged ? 'var(--surface-alt)' : 'var(--danger-soft)'};font-size:0.88rem;">
                      <strong>[${esc(a.alertType)}]</strong> ${esc(a.message)}
                      <div style="font-size:0.76rem;color:var(--muted);">${ApiClient.formatTime(a.createdAt)}</div>
                    </div>
                  `).join('')}
                </div>
              `}
            </div>
          </div>
        `;
      }

      if (activeTab === 'cooling') {
        const isManual = c.fanMode === 'MANUAL';
        return `
          <div class="grid-2">
            <div class="card">
              <h3 style="margin-top:0;">Điều khiển Quạt & Làm lạnh</h3>
              <form id="cooling-form">
                <div class="form-row">
                  <label>Chế độ quạt làm lạnh</label>
                  <select id="cool-mode">
                    <option value="AUTO" ${!isManual ? 'selected' : ''}>Tự động theo nhiệt độ (AUTO trên ESP32)</option>
                    <option value="MANUAL" ${isManual ? 'selected' : ''}>Thủ công (MANUAL PWM)</option>
                  </select>
                </div>
                <div class="form-row">
                  <label>Tốc độ quạt thủ công PWM: <strong id="pwm-val-label">${c.manualFanPwm}%</strong></label>
                  <input id="cool-manual-pwm" type="range" min="0" max="100" value="${c.manualFanPwm}">
                </div>
                <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;">
                  <div class="form-row">
                    <label>Auto Min (°C)</label>
                    <input id="cool-tmin" type="number" step="0.5" value="${c.autoTempMin}">
                  </div>
                  <div class="form-row">
                    <label>Auto Max (°C)</label>
                    <input id="cool-tmax" type="number" step="0.5" value="${c.autoTempMax}">
                  </div>
                  <div class="form-row">
                    <label>PWM Min (%)</label>
                    <input id="cool-pmin" type="number" min="0" max="100" value="${c.fanMinPwm}">
                  </div>
                  <div class="form-row">
                    <label>PWM Max (%)</label>
                    <input id="cool-pmax" type="number" min="0" max="100" value="${c.fanMaxPwm}">
                  </div>
                  <div class="form-row">
                    <label>Cảnh báo quá nhiệt (°C)</label>
                    <input id="cool-alert" type="number" step="0.5" value="${c.alertTempMax}">
                  </div>
                  <div class="form-row">
                    <label>Chu kỳ ghi log (giây)</label>
                    <input id="cool-interval" type="number" min="10" max="3600" value="${c.envLogIntervalSec}">
                  </div>
                </div>
                <button type="submit" class="btn btn-primary" style="width:100%;">Áp dụng & Đồng bộ ESP32</button>
              </form>
            </div>

            <div class="card">
              <h3 style="margin-top:0;">Test Phần Cứng (Qua ESP32)</h3>
              <p style="font-size:0.86rem;color:var(--muted);margin-top:0;">
                Dòng điện hiện tại — S1+3 (GPIO8): <strong data-live="cur13">${formatAmps(t ? t.servo13CurrentA : null)}</strong>
                • S2 (GPIO3): <strong data-live="cur2">${formatAmps(t ? t.servo2CurrentA : null)}</strong>
              </p>
              <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:14px;">
                <button class="btn btn-primary hw-test-btn" data-action="DISPENSE_TEST">Đẩy thử 1 dĩa</button>
                <button class="btn btn-secondary hw-test-btn" data-action="READ_LASER" ${s.laserEnabled ? '' : 'disabled'}>${s.laserEnabled ? 'Đọc cảm biến Laser' : 'Đọc Laser (Đang tắt)'}</button>
                <button class="btn btn-secondary hw-test-btn" data-action="CLAMP_CLOSE">Kẹp chén (S1+S2)</button>
                <button class="btn btn-secondary hw-test-btn" data-action="CLAMP_OPEN">Nhả chén (S1+S2)</button>
                <button class="btn btn-secondary hw-test-btn" data-action="SLIDER_PUSH">Đẩy thanh trượt (S3)</button>
                <button class="btn btn-secondary hw-test-btn" data-action="SLIDER_RETRACT">Rút thanh trượt (S3)</button>
                <button class="btn btn-outline hw-test-btn" data-action="SLIDER_STOP">Dừng Servo 3</button>
                <button class="btn btn-secondary hw-test-btn" data-action="PING">Ping ESP32</button>
                <button class="btn btn-secondary hw-test-btn" data-action="SERVO_1">Test Servo 1 (G15)</button>
                <button class="btn btn-secondary hw-test-btn" data-action="SERVO_2">Test Servo 2 (G16)</button>
              </div>
              <div style="display:flex;gap:10px;flex-wrap:wrap;margin-bottom:12px;">
                <button id="cool-maint-btn" class="btn btn-warn">${dashboard.state === 'MAINTENANCE' ? 'Tắt chế độ Bảo trì' : 'Bật chế độ Bảo trì'}</button>
                ${dashboard.state === 'ERROR_JAMMED' ? `<button id="cool-clear-jam" class="btn btn-danger">Xác nhận đã gỡ kẹt</button>` : ''}
              </div>
              <div id="hw-test-output" style="background:var(--surface-alt);border:1px solid var(--border);border-radius:10px;padding:10px;font-size:0.85rem;color:var(--muted);">
                Sẵn sàng nhận kết quả test...
              </div>
            </div>
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Cấu hình Servo (Kẹp/Nhả Chén 180° & Thanh Trượt 360°)</h3>
            <form id="servo-form">
              <div style="display:grid;grid-template-columns:repeat(auto-fit, minmax(180px, 1fr));gap:12px;">
                <div class="form-row">
                  <label>Servo 1 (GPIO15) — Góc mở/nhả (0–180°)</label>
                  <input id="srv-1-open" type="number" min="0" max="180" value="${s.servo1OpenAngle ?? 90}">
                </div>
                <div class="form-row">
                  <label>Servo 1 (GPIO15) — Góc kẹp chén (0–180°)</label>
                  <input id="srv-1-clamp" type="number" min="0" max="180" value="${s.servo1ClampAngle ?? 135}">
                </div>
                <div class="form-row">
                  <label>Servo 2 (GPIO16) — Góc mở/nhả (0–180°)</label>
                  <input id="srv-2-open" type="number" min="0" max="180" value="${s.servo2OpenAngle ?? 90}">
                </div>
                <div class="form-row">
                  <label>Servo 2 (GPIO16) — Góc kẹp chén (0–180°)</label>
                  <input id="srv-2-clamp" type="number" min="0" max="180" value="${s.servo2ClampAngle ?? 45}">
                </div>
                <div class="form-row">
                  <label>Servo 3 (GPIO18) — Xung dừng (1000–2000 us)</label>
                  <input id="srv-3-stop" type="number" min="1000" max="2000" value="${s.servo3StopUs ?? 1500}">
                </div>
                <div class="form-row">
                  <label>Servo 3 — Xung ĐẨY (1000–2000 us)</label>
                  <input id="srv-3-push-us" type="number" min="1000" max="2000" value="${s.servo3PushPulseUs ?? 1700}">
                </div>
                <div class="form-row">
                  <label>Servo 3 — Thời gian ĐẨY (ms)</label>
                  <input id="srv-3-push-ms" type="number" min="50" max="15000" step="50" value="${s.servo3PushDurationMs ?? 1000}">
                </div>
                <div class="form-row">
                  <label>Servo 3 — Xung RÚT (1000–2000 us)</label>
                  <input id="srv-3-ret-us" type="number" min="1000" max="2000" value="${s.servo3RetractPulseUs ?? 1300}">
                </div>
                <div class="form-row">
                  <label>Servo 3 — Thời gian RÚT (ms)</label>
                  <input id="srv-3-ret-ms" type="number" min="50" max="15000" step="50" value="${s.servo3RetractDurationMs ?? 1000}">
                </div>
                <div class="form-row">
                  <label>Phát hiện dĩa rơi bằng Laser</label>
                  <select id="srv-laser-enabled">
                    <option value="false" ${!s.laserEnabled ? 'selected' : ''}>Tắt (Không dùng cảm biến laser)</option>
                    <option value="true" ${s.laserEnabled ? 'selected' : ''}>Bật (Xác nhận dĩa rơi bằng laser)</option>
                  </select>
                </div>
              </div>
              <button type="submit" class="btn btn-primary" style="width:100%;margin-top:6px;">Lưu & Đồng bộ cấu hình Servo xuống ESP32</button>
            </form>
          </div>
        `;
      }

      if (activeTab === 'inventory') {
        const slots = Array.from({ length: p.maxCapacity }, (_, i) => {
          const filled = i < dashboard.currentStock;
          return `<div class="tray-slot ${filled ? 'filled' : ''}">${filled ? 'Dĩa #' + (i + 1) : 'Trống'}</div>`;
        }).join('');

        return `
          <div class="grid-2">
            <div class="card">
              <h3 style="margin-top:0;">Quản lý Tồn kho (${dashboard.currentStock}/${p.maxCapacity} dĩa)</h3>
              <div class="stack-gauge">${slots}</div>
              <div style="display:flex;gap:10px;margin-bottom:14px;flex-wrap:wrap;">
                <button id="inv-fill-max" class="btn btn-primary">Nạp đầy (${p.maxCapacity} dĩa)</button>
                <button id="inv-empty" class="btn btn-outline">Đặt về 0</button>
              </div>
              <form id="inv-set-form" style="display:flex;gap:10px;align-items:flex-end;">
                <div class="form-row" style="margin:0;flex:1;">
                  <label>Nhập số lượng tồn kho (0..${p.maxCapacity})</label>
                  <input id="inv-qty-input" type="number" min="0" max="${p.maxCapacity}" value="${dashboard.currentStock}">
                </div>
                <button type="submit" class="btn btn-secondary">Cập nhật</button>
              </form>
            </div>

            <div class="card">
              <h3 style="margin-top:0;">Cấu hình Sản phẩm & Phần cứng</h3>
              <form id="product-form">
                <div class="form-row">
                  <label>Tên sản phẩm</label>
                  <input id="prod-name" type="text" value="${esc(p.productName)}" required>
                </div>
                <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;">
                  <div class="form-row">
                    <label>Đơn giá (VNĐ)</label>
                    <input id="prod-price" type="number" min="1000" step="1000" value="${p.unitPrice}">
                  </div>
                  <div class="form-row">
                    <label>Sức chứa tối đa (dĩa)</label>
                    <input id="prod-cap" type="number" min="1" max="100" value="${p.maxCapacity}">
                  </div>
                  <div class="form-row">
                    <label>Timeout Laser (ms)</label>
                    <input id="prod-laser-ms" type="number" min="1000" max="30000" step="500" value="${p.laserTimeoutMs}">
                  </div>
                  <div class="form-row">
                    <label>Số lần tự thử lại khi kẹt</label>
                    <input id="prod-retry" type="number" min="0" max="3" value="${p.dispenseMaxRetry}">
                  </div>
                </div>
                <button type="submit" class="btn btn-primary" style="width:100%;">Lưu cấu hình sản phẩm</button>
              </form>
            </div>
          </div>

          <div class="card" style="margin-bottom:16px;">
            <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;margin-bottom:10px;">
              <h3 style="margin:0;">Lịch sử Thanh toán & Đơn hàng</h3>
              <div>Hôm nay: <strong>${ApiClient.formatVnd(ordersData.todayRevenue)}</strong> (${ordersData.todayOrders} đơn)</div>
            </div>
            <div class="table-wrap">
              <table>
                <thead><tr><th>Mã đơn</th><th>SL / Đã ra</th><th>Tổng tiền</th><th>Cổng</th><th>Trạng thái</th><th>Thời gian</th></tr></thead>
                <tbody>
                  ${(ordersData.items || []).map(o => `
                    <tr>
                      <td><strong>${esc(o.orderCode)}</strong></td>
                      <td>${o.deliveredQty}/${o.quantity}</td>
                      <td>${ApiClient.formatVnd(o.totalAmount)}</td>
                      <td>${esc(o.paymentProvider)}</td>
                      <td>${esc(o.status)}</td>
                      <td>${ApiClient.formatTime(o.createdAt)}</td>
                    </tr>
                  `).join('') || '<tr><td colspan="6">Chưa có giao dịch nào</td></tr>'}
                </tbody>
              </table>
            </div>
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Lịch sử Nhập/Xuất kho</h3>
            <div class="table-wrap">
              <table>
                <thead><tr><th>Thay đổi</th><th>Trước → Sau</th><th>Lý do</th><th>Người thực hiện</th><th>Thời gian</th></tr></thead>
                <tbody>
                  ${(invLogs || []).slice(0, 20).map(l => `
                    <tr>
                      <td>${l.delta >= 0 ? '+' + l.delta : l.delta}</td>
                      <td>${l.stockBefore} → <strong>${l.stockAfter}</strong></td>
                      <td>${esc(l.reason)}</td>
                      <td>${esc(l.actor)}</td>
                      <td>${ApiClient.formatTime(l.createdAt)}</td>
                    </tr>
                  `).join('') || '<tr><td colspan="5">Chưa có log tồn kho</td></tr>'}
                </tbody>
              </table>
            </div>
          </div>
        `;
      }

      if (activeTab === 'logs') {
        return `
          <div class="card" style="margin-bottom:16px;">
            <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:10px;">
              <h3 style="margin:0;">Biểu đồ Nhiệt độ & Độ ẩm</h3>
              <div style="display:flex;gap:8px;align-items:center;">
                <select id="log-hours-select" style="padding:8px 10px;border-radius:10px;border:1px solid var(--border);">
                  <option value="1" ${envHours === 1 ? 'selected' : ''}>1 giờ qua</option>
                  <option value="6" ${envHours === 6 ? 'selected' : ''}>6 giờ qua</option>
                  <option value="24" ${envHours === 24 ? 'selected' : ''}>24 giờ qua</option>
                </select>
                <button id="export-csv-btn" class="btn btn-secondary">Xuất CSV</button>
              </div>
            </div>
            <canvas id="env-chart-canvas" style="width:100%;height:240px;display:block;"></canvas>
          </div>

          <div class="grid-2">
            <div class="card">
              <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
                <h3 style="margin:0;">Cảnh báo hệ thống (${alertsData.unreadCount || 0} chưa xem)</h3>
                <button id="ack-all-btn" class="btn btn-outline" style="min-height:36px;padding:4px 10px;">Đánh dấu đã xem</button>
              </div>
              <div class="table-wrap" style="max-height:320px;">
                <table>
                  <thead><tr><th>Loại</th><th>Nội dung</th><th>Thời gian</th><th></th></tr></thead>
                  <tbody>
                    ${(alertsData.items || []).map(a => `
                      <tr style="background:${a.acknowledged ? 'transparent' : 'var(--danger-soft)'}">
                        <td><strong>${esc(a.alertType)}</strong></td>
                        <td style="white-space:normal;min-width:180px;">${esc(a.message)}</td>
                        <td>${ApiClient.formatTime(a.createdAt)}</td>
                        <td>${a.acknowledged ? 'Đã xem' : `<button class="btn btn-secondary ack-one-btn" data-id="${a.id}" style="min-height:32px;padding:4px 8px;">OK</button>`}</td>
                      </tr>
                    `).join('') || '<tr><td colspan="4">Không có cảnh báo</td></tr>'}
                  </tbody>
                </table>
              </div>
            </div>

            <div class="card">
              <h3 style="margin-top:0;">Nhật ký Môi trường gần đây</h3>
              <div class="table-wrap" style="max-height:320px;">
                <table>
                  <thead><tr><th>Nhiệt độ</th><th>Độ ẩm</th><th>Quạt</th><th>Thời gian</th></tr></thead>
                  <tbody>
                    ${(envLogs || []).slice(0, 40).map(l => `
                      <tr>
                        <td><strong>${Number(l.temperature).toFixed(1)}°C</strong></td>
                        <td>${Number(l.humidity).toFixed(1)}%</td>
                        <td>${esc(l.fanMode)} (${l.fanPwm}%)</td>
                        <td>${ApiClient.formatTime(l.recordedAt)}</td>
                      </tr>
                    `).join('') || '<tr><td colspan="4">Chưa có bản ghi log nào</td></tr>'}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        `;
      }

      // tab === 'system'
      return `
        <div class="grid-2">
          <div class="card" style="text-align:center;">
            <h3 style="margin-top:0;">Kết nối Mobile Admin qua Wi-Fi</h3>
            ${networkInfo ? `
              <img class="qr-preview" src="${networkInfo.mobileQrBase64}" alt="Mobile QR">
              <div style="font-size:0.9rem;margin-top:8px;">
                Quét QR trên điện thoại cùng Wi-Fi để mở:<br>
                <strong>${esc(networkInfo.mobileUrl)}</strong>
              </div>
            ` : '<p>Đang tải thông tin mạng...</p>'}
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Kết nối Phần cứng ESP32-S3 (USB Serial)</h3>
            <p style="font-size:0.86rem;color:var(--muted);">
              Trạng thái: ${dashboard.hardwareConnected
                ? `<span style="color:var(--primary-dark);font-weight:700;">Đã kết nối (${esc(dashboard.portInfo)})</span>`
                : `<span style="color:var(--danger);font-weight:700;">Chưa kết nối</span> (${esc(dashboard.portInfo)})`}
            </p>
            ${isPcMode ? `
              <form id="serial-conn-form">
                <div class="form-row">
                  <label>Cổng COM Serial (115200 bps)</label>
                  <select id="sys-serial-port">
                    <option value="">-- Chọn cổng COM --</option>
                    ${(serialPorts || []).map(sp => `<option value="${esc(sp.portName)}" ${dashboard.portInfo === sp.portName ? 'selected' : ''}>${esc(sp.portName)} - ${esc(sp.description)}</option>`).join('')}
                  </select>
                </div>
                <div style="display:flex;gap:8px;flex-wrap:wrap;">
                  <button type="submit" class="btn btn-primary" style="flex:1;">Kết nối USB Serial</button>
                  <button type="button" id="serial-disconnect-btn" class="btn btn-outline">Ngắt kết nối</button>
                  <button type="button" id="serial-refresh-btn" class="btn btn-secondary">Làm mới</button>
                </div>
              </form>
            ` : '<p style="color:var(--muted);">Chỉ cấu hình cổng COM trực tiếp trên Laptop PC.</p>'}
          </div>
        </div>

        <div class="grid-2">
          <div class="card">
            <h3 style="margin-top:0;">Cổng thanh toán PayOS</h3>
            ${payOsInfo ? `
              <p style="font-size:0.86rem;color:var(--muted);">Chế độ hiện tại: <strong>${esc(payOsInfo.mode)}</strong></p>
              ${isPcMode ? `
                <form id="payos-form">
                  <div class="form-row">
                    <label>Chế độ PayOS</label>
                    <select id="payos-mode">
                      <option value="MOCK" ${payOsInfo.mode === 'MOCK' ? 'selected' : ''}>Giả lập QR + Nút Đã nhận tiền (MOCK)</option>
                      <option value="LIVE" ${payOsInfo.mode === 'LIVE' ? 'selected' : ''}>PayOS API Thật (LIVE)</option>
                    </select>
                  </div>
                  <div class="form-row">
                    <label>Client ID ${payOsInfo.clientIdConfigured ? '(Đã lưu: ' + esc(payOsInfo.clientIdMasked) + ')' : ''}</label>
                    <input id="payos-client" type="text" placeholder="Để trống nếu giữ nguyên">
                  </div>
                  <div class="form-row">
                    <label>API Key ${payOsInfo.apiKeyConfigured ? '(Đã cấu hình)' : ''}</label>
                    <input id="payos-api" type="password" placeholder="Để trống nếu giữ nguyên">
                  </div>
                  <div class="form-row">
                    <label>Checksum Key ${payOsInfo.checksumConfigured ? '(Đã cấu hình)' : ''}</label>
                    <input id="payos-checksum" type="password" placeholder="Để trống nếu giữ nguyên">
                  </div>
                  <button type="submit" class="btn btn-primary" style="width:100%;">Lưu cấu hình PayOS</button>
                </form>
              ` : '<p style="color:var(--muted);">Cấu hình khóa PayOS chỉ chỉnh trên Laptop PC.</p>'}
            ` : ''}
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Tài khoản Quản trị</h3>
            <form id="pass-form">
              <div class="form-row">
                <label>Mật khẩu hiện tại</label>
                <input id="pass-old" type="password" required>
              </div>
              <div class="form-row">
                <label>Mật khẩu mới (tối thiểu 6 ký tự)</label>
                <input id="pass-new" type="password" minlength="6" required>
              </div>
              <button type="submit" class="btn btn-secondary" style="width:100%;margin-bottom:10px;">Đổi mật khẩu</button>
            </form>
            <button id="sys-logout-btn" class="btn btn-danger" style="width:100%;">Đăng xuất</button>
          </div>
        </div>
      `;
    }

    function bindTabEvents(coolingCfg) {
      container.querySelectorAll('.nav-item').forEach((btn) => {
        btn.addEventListener('click', async () => {
          activeTab = btn.dataset.tab;
          await refreshAll();
        });
      });

      const exitBtn = container.querySelector('#top-exit-kiosk');
      if (exitBtn && onExitToKiosk) {
        exitBtn.addEventListener('click', onExitToKiosk);
      }

      const bannerClear = container.querySelector('#banner-clear-jam');
      if (bannerClear) {
        bannerClear.addEventListener('click', async () => {
          await ApiClient.post('/api/admin/machine/clear-jam', {}, true);
          ApiClient.showToast('Đã gỡ khóa kẹt dĩa');
          await refreshAll();
        });
      }

      if (activeTab === 'overview') {
        const fillBtn = container.querySelector('#ov-fill-max');
        if (fillBtn) fillBtn.addEventListener('click', async () => {
          await ApiClient.post('/api/admin/inventory/fill', { newStock: dashboard.product.maxCapacity, reason: 'Nạp đầy nhanh' }, true);
          ApiClient.showToast('Đã nạp đầy tồn kho');
          await refreshAll();
        });
        const pingBtn = container.querySelector('#ov-ping');
        if (pingBtn) pingBtn.addEventListener('click', async () => {
          try {
            const res = await ApiClient.post('/api/admin/hardware/test', { action: 'PING' }, true);
            ApiClient.showToast(res.result?.message || 'Ping ESP32 thành công');
          } catch (e) { ApiClient.showToast(e.message); }
        });
        const maintBtn = container.querySelector('#ov-toggle-maint');
        if (maintBtn) maintBtn.addEventListener('click', async () => {
          try {
            await ApiClient.put('/api/admin/machine/maintenance', { enabled: dashboard.state !== 'MAINTENANCE' }, true);
            await refreshAll();
          } catch (e) { ApiClient.showToast(e.message); }
        });
        const clearJam = container.querySelector('#ov-clear-jam');
        if (clearJam) clearJam.addEventListener('click', async () => {
          await ApiClient.post('/api/admin/machine/clear-jam', {}, true);
          await refreshAll();
        });
      }

      if (activeTab === 'cooling') {
        const pwmSlider = container.querySelector('#cool-manual-pwm');
        const pwmLabel = container.querySelector('#pwm-val-label');
        if (pwmSlider && pwmLabel) {
          pwmSlider.addEventListener('input', () => { pwmLabel.textContent = pwmSlider.value + '%'; });
        }
        const coolForm = container.querySelector('#cooling-form');
        if (coolForm) {
          coolForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
              await ApiClient.put('/api/admin/cooling', {
                fanMode: container.querySelector('#cool-mode').value,
                manualFanPwm: Number(container.querySelector('#cool-manual-pwm').value),
                autoTempMin: Number(container.querySelector('#cool-tmin').value),
                autoTempMax: Number(container.querySelector('#cool-tmax').value),
                fanMinPwm: Number(container.querySelector('#cool-pmin').value),
                fanMaxPwm: Number(container.querySelector('#cool-pmax').value),
                alertTempMax: Number(container.querySelector('#cool-alert').value),
                envLogIntervalSec: Number(container.querySelector('#cool-interval').value)
              }, true);
              ApiClient.showToast('Đã đồng bộ cài đặt làm lạnh xuống ESP32');
              await refreshAll();
            } catch (err) { ApiClient.showToast(err.message); }
          });
        }

        const outBox = container.querySelector('#hw-test-output');
        container.querySelectorAll('.hw-test-btn').forEach((btn) => {
          btn.addEventListener('click', async () => {
            const action = btn.dataset.action;
            outBox.textContent = `Đang gửi lệnh ${action}...`;
            try {
              const res = await ApiClient.post('/api/admin/hardware/test', { action }, true);
              outBox.textContent = JSON.stringify(res.result);
              ApiClient.showToast(`Test ${action} hoàn tất`);
            } catch (err) {
              outBox.textContent = 'Lỗi: ' + err.message;
              ApiClient.showToast(err.message);
            }
          });
        });

        const maintBtn = container.querySelector('#cool-maint-btn');
        if (maintBtn) maintBtn.addEventListener('click', async () => {
          try {
            await ApiClient.put('/api/admin/machine/maintenance', { enabled: dashboard.state !== 'MAINTENANCE' }, true);
            await refreshAll();
          } catch (e) { ApiClient.showToast(e.message); }
        });
        const clearBtn = container.querySelector('#cool-clear-jam');
        if (clearBtn) clearBtn.addEventListener('click', async () => {
          await ApiClient.post('/api/admin/machine/clear-jam', {}, true);
          await refreshAll();
        });

        const servoForm = container.querySelector('#servo-form');
        if (servoForm) {
          servoForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
              await ApiClient.put('/api/admin/servo', {
                servo1OpenAngle: Number(container.querySelector('#srv-1-open').value),
                servo1ClampAngle: Number(container.querySelector('#srv-1-clamp').value),
                servo2OpenAngle: Number(container.querySelector('#srv-2-open').value),
                servo2ClampAngle: Number(container.querySelector('#srv-2-clamp').value),
                servo3StopUs: Number(container.querySelector('#srv-3-stop').value),
                servo3PushPulseUs: Number(container.querySelector('#srv-3-push-us').value),
                servo3PushDurationMs: Number(container.querySelector('#srv-3-push-ms').value),
                servo3RetractPulseUs: Number(container.querySelector('#srv-3-ret-us').value),
                servo3RetractDurationMs: Number(container.querySelector('#srv-3-ret-ms').value),
                laserEnabled: container.querySelector('#srv-laser-enabled').value === 'true'
              }, true);
              ApiClient.showToast('Đã lưu & đồng bộ cấu hình Servo xuống ESP32');
              await refreshAll();
            } catch (err) { ApiClient.showToast(err.message); }
          });
        }
      }

      if (activeTab === 'inventory') {
        container.querySelector('#inv-fill-max').addEventListener('click', async () => {
          await ApiClient.post('/api/admin/inventory/fill', { newStock: dashboard.product.maxCapacity, reason: 'Nạp đầy chồng dĩa' }, true);
          ApiClient.showToast('Đã nạp đầy kho');
          await refreshAll();
        });
        container.querySelector('#inv-empty').addEventListener('click', async () => {
          await ApiClient.post('/api/admin/inventory/fill', { newStock: 0, reason: 'Đặt tồn kho về 0' }, true);
          await refreshAll();
        });
        container.querySelector('#inv-set-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            const val = Number(container.querySelector('#inv-qty-input').value);
            await ApiClient.post('/api/admin/inventory/fill', { newStock: val, reason: 'Điều chỉnh số lượng' }, true);
            ApiClient.showToast('Đã cập nhật tồn kho');
            await refreshAll();
          } catch (err) { ApiClient.showToast(err.message); }
        });
        container.querySelector('#product-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await ApiClient.put('/api/admin/product', {
              productName: container.querySelector('#prod-name').value.trim(),
              unitPrice: Number(container.querySelector('#prod-price').value),
              maxCapacity: Number(container.querySelector('#prod-cap').value),
              laserTimeoutMs: Number(container.querySelector('#prod-laser-ms').value),
              dispenseMaxRetry: Number(container.querySelector('#prod-retry').value)
            }, true);
            ApiClient.showToast('Đã lưu cấu hình sản phẩm');
            await refreshAll();
          } catch (err) { ApiClient.showToast(err.message); }
        });
      }

      if (activeTab === 'logs') {
        container.querySelector('#log-hours-select').addEventListener('change', async (e) => {
          envHours = Number(e.target.value);
          await refreshAll();
        });
        container.querySelector('#export-csv-btn').addEventListener('click', async () => {
          const res = await fetch(`/api/admin/logs/environment/export?hours=${envHours}`, {
            headers: { 'Authorization': 'Bearer ' + ApiClient.getToken() }
          });
          if (!res.ok) {
            ApiClient.showToast('Không thể xuất CSV');
            return;
          }
          const blob = await res.blob();
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = `environment_logs_${envHours}h.csv`;
          a.click();
          URL.revokeObjectURL(url);
        });
        container.querySelector('#ack-all-btn').addEventListener('click', async () => {
          await ApiClient.post('/api/admin/alerts/ack-all', {}, true);
          await refreshAll();
        });
        container.querySelectorAll('.ack-one-btn').forEach((btn) => {
          btn.addEventListener('click', async () => {
            await ApiClient.post(`/api/admin/alerts/${btn.dataset.id}/ack`, {}, true);
            await refreshAll();
          });
        });
      }

      if (activeTab === 'system') {
        const serialForm = container.querySelector('#serial-conn-form');
        if (serialForm) {
          serialForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
              await ApiClient.put('/api/admin/system/serial', {
                action: 'CONNECT',
                serialPort: container.querySelector('#sys-serial-port').value
              }, true);
              ApiClient.showToast('Đã kết nối USB Serial ESP32');
              await refreshAll();
            } catch (err) { ApiClient.showToast(err.message); }
          });
          container.querySelector('#serial-disconnect-btn').addEventListener('click', async () => {
            await ApiClient.put('/api/admin/system/serial', { action: 'DISCONNECT', serialPort: '' }, true);
            ApiClient.showToast('Đã ngắt kết nối ESP32');
            await refreshAll();
          });
          container.querySelector('#serial-refresh-btn').addEventListener('click', async () => {
            await refreshAll();
            ApiClient.showToast('Đã làm mới danh sách cổng COM');
          });
        }
        const payForm = container.querySelector('#payos-form');
        if (payForm) {
          payForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
              await ApiClient.put('/api/admin/system/payos', {
                mode: container.querySelector('#payos-mode').value,
                clientId: container.querySelector('#payos-client').value,
                apiKey: container.querySelector('#payos-api').value,
                checksumKey: container.querySelector('#payos-checksum').value
              }, true);
              ApiClient.showToast('Đã lưu cấu hình PayOS');
              await refreshAll();
            } catch (err) { ApiClient.showToast(err.message); }
          });
        }
        container.querySelector('#pass-form').addEventListener('submit', async (e) => {
          e.preventDefault();
          try {
            await ApiClient.post('/api/auth/change-password', {
              oldPassword: container.querySelector('#pass-old').value,
              newPassword: container.querySelector('#pass-new').value
            }, true);
            ApiClient.showToast('Đổi mật khẩu thành công');
            container.querySelector('#pass-old').value = '';
            container.querySelector('#pass-new').value = '';
          } catch (err) { ApiClient.showToast(err.message); }
        });
        container.querySelector('#sys-logout-btn').addEventListener('click', async () => {
          try { await ApiClient.post('/api/auth/logout', {}, true); } catch (_) {}
          ApiClient.setToken('');
          renderLogin();
        });
      }
    }

    // Khoi tao mount
    if (ApiClient.getToken()) {
      subscribeWs();
      refreshAll();
    } else {
      renderLogin();
    }

    return {
      destroy() {
        mounted = false;
        if (wsUnsub) wsUnsub();
      }
    };
  }

  return { mount };
})();
