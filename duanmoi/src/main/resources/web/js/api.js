const ApiClient = (() => {
  const TOKEN_KEY = 'fv_admin_token';
  const listeners = new Set();
  let ws = null;
  let reconnectTimer = null;

  function getToken() {
    return localStorage.getItem(TOKEN_KEY) || '';
  }

  function setToken(token) {
    if (token) {
      localStorage.setItem(TOKEN_KEY, token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  }

  async function request(method, path, body = null, useAuth = false) {
    const headers = { 'Content-Type': 'application/json' };
    if (useAuth && getToken()) {
      headers['Authorization'] = 'Bearer ' + getToken();
    }
    const res = await fetch(path, {
      method,
      headers,
      body: body !== null ? JSON.stringify(body) : undefined
    });
    const text = await res.text();
    let data = {};
    try {
      data = text ? JSON.parse(text) : {};
    } catch (_) {
      data = { message: text };
    }
    if (!res.ok) {
      const err = new Error(data.message || ('HTTP ' + res.status));
      err.status = res.status;
      err.code = data.error || 'ERROR';
      throw err;
    }
    return data;
  }

  function connectWs() {
    if (ws && (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING)) {
      return;
    }
    const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
    ws = new WebSocket(`${proto}//${location.host}/ws/events`);
    ws.onmessage = (evt) => {
      try {
        const msg = JSON.parse(evt.data);
        listeners.forEach((fn) => fn(msg));
      } catch (_) {}
    };
    ws.onclose = () => {
      clearTimeout(reconnectTimer);
      reconnectTimer = setTimeout(connectWs, 2500);
    };
  }

  function onWsEvent(fn) {
    listeners.add(fn);
    connectWs();
    return () => listeners.delete(fn);
  }

  function formatVnd(amount) {
    return Number(amount || 0).toLocaleString('vi-VN') + 'đ';
  }

  function formatTime(iso) {
    if (!iso) return '-';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return iso;
    return d.toLocaleString('vi-VN');
  }

  function showToast(msg) {
    const existing = document.getElementById('global-toast');
    if (existing) existing.remove();
    const div = document.createElement('div');
    div.id = 'global-toast';
    div.className = 'toast';
    div.textContent = msg;
    document.body.appendChild(div);
    setTimeout(() => div.remove(), 3200);
  }

  return {
    getToken,
    setToken,
    get: (path, auth = false) => request('GET', path, null, auth),
    post: (path, body, auth = false) => request('POST', path, body, auth),
    put: (path, body, auth = false) => request('PUT', path, body, auth),
    onWsEvent,
    formatVnd,
    formatTime,
    showToast
  };
})();
