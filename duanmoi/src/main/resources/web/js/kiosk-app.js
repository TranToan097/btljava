(() => {
  const kioskRoot = document.getElementById('kiosk-root');
  const adminRoot = document.getElementById('admin-root');

  let statusData = null;
  let selectedQty = 1;
  let activePayment = null; // { order, payment, expiresAt }
  let dispenseProgress = null; // { orderCode, phase, current, total, message }
  let countdownTimer = null;
  let autoResetTimer = null;
  let adminInstance = null;
  let holdTimer = null;

  async function loadStatus() {
    statusData = await ApiClient.get('/api/kiosk/status', false);
    if (statusData.activePayment) {
      activePayment = statusData.activePayment;
      startCountdown();
    } else if (statusData.state !== 'AWAITING_PAYMENT') {
      activePayment = null;
      stopCountdown();
    }
    const maxQty = Math.max(1, statusData.currentStock || 1);
    if (selectedQty > maxQty) selectedQty = maxQty;
    render();
  }

  function startCountdown() {
    stopCountdown();
    countdownTimer = setInterval(() => {
      const el = document.getElementById('kiosk-countdown');
      if (!el || !activePayment || !activePayment.expiresAt) return;
      const remain = Math.max(0, Math.floor((new Date(activePayment.expiresAt).getTime() - Date.now()) / 1000));
      const mm = String(Math.floor(remain / 60)).padStart(2, '0');
      const ss = String(remain % 60).padStart(2, '0');
      el.textContent = `Hết hạn sau ${mm}:${ss}`;
      if (remain <= 0) {
        stopCountdown();
        loadStatus();
      }
    }, 500);
  }

  function stopCountdown() {
    if (countdownTimer) {
      clearInterval(countdownTimer);
      countdownTimer = null;
    }
  }

  function openAdminMode() {
    kioskRoot.classList.add('hidden');
    adminRoot.classList.remove('hidden');
    if (adminInstance) adminInstance.destroy();
    adminInstance = AdminPanel.mount(adminRoot, {
      isPcMode: true,
      onExitToKiosk: () => {
        if (adminInstance) {
          adminInstance.destroy();
          adminInstance = null;
        }
        adminRoot.classList.add('hidden');
        kioskRoot.classList.remove('hidden');
        loadStatus();
      }
    });
  }

  function render() {
    if (!statusData) return;
    const p = statusData.product;
    const stock = statusData.currentStock || 0;
    const state = statusData.state;
    const t = statusData.telemetry;
    const tempBadge = (t && t.temp != null && t.humidity != null)
      ? `<span>${Number(t.temp).toFixed(1)}°C • ${Number(t.humidity).toFixed(0)}%</span>`
      : `<span>Cảm biến: Không có</span>`;

    let mainBody = '';
    if (state === 'OUT_OF_STOCK') {
      mainBody = `
        <div class="card kiosk-overlay-banner">
          <div style="font-size:4rem;">🥭</div>
          <h2>Tạm Hết Hàng</h2>
          <p style="color:var(--muted);">Các dĩa trái cây tươi đã bán hết. Nhân viên sẽ bổ sung ngay trong ít phút.</p>
        </div>
      `;
    } else if (state === 'MAINTENANCE') {
      mainBody = `
        <div class="card kiosk-overlay-banner">
          <div style="font-size:4rem;">🛠️</div>
          <h2>Máy Đang Bảo Trì</h2>
          <p style="color:var(--muted);">Hệ thống đang được kiểm tra kỹ thuật. Xin quý khách quay lại sau.</p>
        </div>
      `;
    } else if (state === 'ERROR_JAMMED') {
      mainBody = `
        <div class="card kiosk-overlay-banner">
          <div style="font-size:4rem;">⚠️</div>
          <h2 style="color:var(--danger);">Máy Đang Tạm Khóa (Kẹt Dĩa)</h2>
          <p style="color:var(--muted);">Vui lòng liên hệ nhân viên hỗ trợ để kiểm tra khay ra hàng.</p>
        </div>
      `;
    } else if (state === 'DISCONNECTED') {
      mainBody = `
        <div class="card kiosk-overlay-banner">
          <div style="font-size:4rem;">🔌</div>
          <h2 style="color:var(--danger);">Chưa Kết Nối Phần Cứng</h2>
          <p style="color:var(--muted);">Đang chờ kết nối USB tới bộ điều khiển ESP32-S3.</p>
        </div>
      `;
    } else {
      const total = selectedQty * p.unitPrice;
      mainBody = `
        <div class="card kiosk-card">
          <div class="fruit-visual">
            <div class="fruit-emoji">🍉🥭🍍</div>
            <h2 style="margin:12px 0 4px;">${p.productName}</h2>
            <div class="badge badge-ok">Còn ${stock}/${p.maxCapacity} dĩa trong khoang lạnh</div>
          </div>

          <div>
            <div style="color:var(--muted);font-weight:600;">Đơn giá</div>
            <div class="price-tag">${ApiClient.formatVnd(p.unitPrice)} <span style="font-size:1rem;color:var(--muted);font-weight:600;">/ dĩa</span></div>

            <div style="color:var(--muted);font-weight:600;margin-top:12px;">Chọn số lượng</div>
            <div class="qty-control">
              <button class="qty-btn" id="qty-minus" ${selectedQty <= 1 ? 'disabled' : ''}>−</button>
              <div class="qty-value">${selectedQty}</div>
              <button class="qty-btn" id="qty-plus" ${selectedQty >= stock ? 'disabled' : ''}>+</button>
            </div>

            <div class="total-row">
              <span style="font-weight:600;color:var(--muted);">Thành tiền</span>
              <span style="font-size:1.75rem;font-weight:800;color:var(--primary-dark);">${ApiClient.formatVnd(total)}</span>
            </div>

            <button id="buy-now-btn" class="btn btn-primary btn-lg" style="width:100%;" ${state !== 'IDLE' ? 'disabled' : ''}>
              Thanh toán QR
            </button>
          </div>
        </div>
      `;
    }

    let modalHtml = '';
    if (activePayment && state === 'AWAITING_PAYMENT') {
      const ord = activePayment.order;
      const pay = activePayment.payment;
      modalHtml = `
        <div class="modal-backdrop">
          <div class="modal-box">
            <div id="kiosk-countdown" class="countdown-pill">Hết hạn sau 03:00</div>
            <h2 style="margin:4px 0;">Quét Mã QR Để Thanh Toán</h2>
            <div style="color:var(--muted);font-size:0.9rem;">Mã đơn: <strong>${ord.orderCode}</strong></div>
            <img class="qr-preview" src="${pay.qrImageBase64}" alt="QR Thanh toan">
            <div style="font-size:1.5rem;font-weight:800;color:var(--primary-dark);margin:8px 0;">
              ${ApiClient.formatVnd(ord.totalAmount)} (${ord.quantity} dĩa)
            </div>
            <div style="display:flex;flex-direction:column;gap:10px;margin-top:12px;">
              ${pay.mockMode ? `<button id="simulate-paid-btn" class="btn btn-primary btn-lg">Giả lập: Đã nhận được tiền</button>` : `<div style="color:var(--muted);font-size:0.88rem;">Đang chờ xác nhận từ PayOS...</div>`}
              <button id="cancel-order-btn" class="btn btn-secondary">Hủy giao dịch</button>
            </div>
          </div>
        </div>
      `;
    } else if (dispenseProgress) {
      const isDone = dispenseProgress.phase === 'COMPLETED';
      const isJam = dispenseProgress.phase === 'JAMMED';
      modalHtml = `
        <div class="modal-backdrop">
          <div class="modal-box">
            <div style="font-size:3.5rem;">${isDone ? '✅' : isJam ? '⚠️' : '⚙️'}</div>
            <h2 style="margin:8px 0;color:${isJam ? 'var(--danger)' : 'var(--text)'};">
              ${isDone ? 'Thanh Toán & Nhận Hàng Thành Công!' : isJam ? 'Phát Hiện Kẹt Dĩa!' : 'Đang Lấy Trái Cây...'}
            </h2>
            <p style="font-size:1.05rem;font-weight:600;">${dispenseProgress.message}</p>
            <div style="color:var(--muted);margin-bottom:14px;">
              Mã đơn: <strong>${dispenseProgress.orderCode}</strong> • Đã ra: <strong>${dispenseProgress.current}/${dispenseProgress.total}</strong> dĩa
            </div>
            ${(isDone || isJam) ? `<button id="close-progress-btn" class="btn btn-primary" style="width:100%;">Đóng</button>` : ''}
          </div>
        </div>
      `;
    }

    kioskRoot.innerHTML = `
      <div class="kiosk-shell">
        <header class="kiosk-header">
          <div class="brand-trigger" id="brand-admin-trigger" title="Giữ 3 giây để vào Quản trị (hoặc Ctrl+Shift+A)">
            <div class="brand-logo">🍉</div>
            <div>
              <strong style="font-size:1.1rem;">Fresh Fruit Kiosk</strong>
              <div style="font-size:0.78rem;color:var(--muted);">Máy bán trái cây tươi tự động</div>
            </div>
            <div class="brand-hold-bar" id="brand-hold-bar"></div>
          </div>
          <div style="display:flex;align-items:center;gap:12px;color:var(--muted);font-weight:600;">
            ${tempBadge}
            <span class="badge ${state === 'IDLE' ? 'badge-ok' : 'badge-warn'}">${state}</span>
          </div>
        </header>

        <main class="kiosk-main">${mainBody}</main>
      </div>
      ${modalHtml}
    `;

    bindKioskEvents();
  }

  function bindKioskEvents() {
    const minus = document.getElementById('qty-minus');
    const plus = document.getElementById('qty-plus');
    const buy = document.getElementById('buy-now-btn');

    if (minus) minus.addEventListener('click', () => { if (selectedQty > 1) { selectedQty--; render(); } });
    if (plus) plus.addEventListener('click', () => { if (selectedQty < statusData.currentStock) { selectedQty++; render(); } });
    if (buy) buy.addEventListener('click', async () => {
      try {
        buy.disabled = true;
        const resp = await ApiClient.post('/api/kiosk/orders', { quantity: selectedQty }, false);
        activePayment = resp;
        statusData.state = 'AWAITING_PAYMENT';
        startCountdown();
        render();
      } catch (err) {
        ApiClient.showToast(err.message);
        loadStatus();
      }
    });

    const simBtn = document.getElementById('simulate-paid-btn');
    if (simBtn && activePayment) {
      simBtn.addEventListener('click', async () => {
        try {
          simBtn.disabled = true;
          await ApiClient.post(`/api/kiosk/orders/${activePayment.order.orderCode}/simulate-paid`, {}, false);
          stopCountdown();
          dispenseProgress = {
            orderCode: activePayment.order.orderCode,
            phase: 'DISPENSING',
            current: 0,
            total: activePayment.order.quantity,
            message: 'Đã nhận thanh toán! Đang chuẩn bị đẩy dĩa...'
          };
          activePayment = null;
          render();
        } catch (err) {
          ApiClient.showToast(err.message);
          simBtn.disabled = false;
        }
      });
    }

    const cancelBtn = document.getElementById('cancel-order-btn');
    if (cancelBtn && activePayment) {
      cancelBtn.addEventListener('click', async () => {
        try {
          await ApiClient.post(`/api/kiosk/orders/${activePayment.order.orderCode}/cancel`, {}, false);
          activePayment = null;
          stopCountdown();
          await loadStatus();
        } catch (err) {
          ApiClient.showToast(err.message);
        }
      });
    }

    const closeProg = document.getElementById('close-progress-btn');
    if (closeProg) {
      closeProg.addEventListener('click', () => {
        clearTimeout(autoResetTimer);
        dispenseProgress = null;
        selectedQty = 1;
        loadStatus();
      });
    }

    // Nhan giu logo 3 giay de vao Quan tri
    const trigger = document.getElementById('brand-admin-trigger');
    const bar = document.getElementById('brand-hold-bar');
    if (trigger && bar) {
      const startHold = () => {
        clearTimeout(holdTimer);
        bar.style.transition = 'transform 3s linear';
        bar.style.transform = 'scaleX(1)';
        holdTimer = setTimeout(() => {
          bar.style.transition = 'none';
          bar.style.transform = 'scaleX(0)';
          openAdminMode();
        }, 3000);
      };
      const cancelHold = () => {
        clearTimeout(holdTimer);
        bar.style.transition = 'none';
        bar.style.transform = 'scaleX(0)';
      };
      trigger.addEventListener('mousedown', startHold);
      trigger.addEventListener('touchstart', startHold, { passive: true });
      trigger.addEventListener('mouseup', cancelHold);
      trigger.addEventListener('mouseleave', cancelHold);
      trigger.addEventListener('touchend', cancelHold);
      trigger.addEventListener('touchcancel', cancelHold);
    }
  }

  // Phim tat Ctrl + Shift + A de vao nhanh Admin tren Laptop
  window.addEventListener('keydown', (e) => {
    if (e.ctrlKey && e.shiftKey && e.key.toLowerCase() === 'a') {
      e.preventDefault();
      if (adminRoot.classList.contains('hidden')) {
        openAdminMode();
      }
    }
  });

  ApiClient.onWsEvent((evt) => {
    if (!statusData || !adminRoot.classList.contains('hidden')) return;
    if (evt.type === 'TELEMETRY_UPDATE' && evt.data) {
      statusData.telemetry = evt.data;
      if (!activePayment && !dispenseProgress) render();
    } else if (evt.type === 'MACHINE_STATE_CHANGED' && evt.data) {
      statusData.state = evt.data.state;
      statusData.currentStock = evt.data.currentStock;
      if (!activePayment && !dispenseProgress) render();
    } else if (evt.type === 'ORDER_PROGRESS' && evt.data) {
      dispenseProgress = evt.data;
      render();
      if (evt.data.phase === 'COMPLETED') {
        clearTimeout(autoResetTimer);
        autoResetTimer = setTimeout(() => {
          dispenseProgress = null;
          selectedQty = 1;
          loadStatus();
        }, 5000);
      }
    }
  });

  loadStatus();
})();
