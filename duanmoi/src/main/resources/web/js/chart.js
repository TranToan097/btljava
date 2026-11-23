const EnvChart = (() => {
  function draw(canvas, logs, alertTempMax = 12) {
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    const width = canvas.clientWidth || 600;
    const height = 240;
    const dpr = window.devicePixelRatio || 1;
    canvas.width = width * dpr;
    canvas.height = height * dpr;
    ctx.scale(dpr, dpr);

    ctx.clearRect(0, 0, width, height);
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, width, height);

    const padL = 44, padR = 44, padT = 20, padB = 28;
    const plotW = width - padL - padR;
    const plotH = height - padT - padB;

    if (!logs || logs.length === 0) {
      ctx.fillStyle = '#6b7280';
      ctx.font = '14px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('Chưa có dữ liệu log môi trường', width / 2, height / 2);
      return;
    }

    const points = [...logs].reverse();
    const temps = points.map((p) => Number(p.temperature));
    const maxT = Math.max(alertTempMax + 2, ...temps, 16);
    const minT = Math.min(0, ...temps);

    // Luoi ngang
    ctx.strokeStyle = '#e5e7eb';
    ctx.lineWidth = 1;
    for (let i = 0; i <= 4; i++) {
      const y = padT + (plotH * i) / 4;
      ctx.beginPath();
      ctx.moveTo(padL, y);
      ctx.lineTo(width - padR, y);
      ctx.stroke();

      const tVal = maxT - ((maxT - minT) * i) / 4;
      ctx.fillStyle = '#6b7280';
      ctx.font = '11px sans-serif';
      ctx.textAlign = 'right';
      ctx.fillText(tVal.toFixed(0) + '°C', padL - 6, y + 4);
    }

    // Duong nguong canh bao qua nhiet
    const alertY = padT + plotH * (1 - (alertTempMax - minT) / Math.max(1, maxT - minT));
    if (alertY >= padT && alertY <= padT + plotH) {
      ctx.save();
      ctx.setLineDash([6, 4]);
      ctx.strokeStyle = '#dc2626';
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.moveTo(padL, alertY);
      ctx.lineTo(width - padR, alertY);
      ctx.stroke();
      ctx.restore();
    }

    const xAt = (idx) => points.length === 1 ? padL + plotW / 2 : padL + (plotW * idx) / (points.length - 1);

    // Do am (0..100%)
    ctx.strokeStyle = '#0284c7';
    ctx.lineWidth = 2;
    ctx.beginPath();
    points.forEach((p, idx) => {
      const x = xAt(idx);
      const y = padT + plotH * (1 - Math.min(100, Math.max(0, Number(p.humidity))) / 100);
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();

    // Nhiet do
    ctx.strokeStyle = '#16a34a';
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    points.forEach((p, idx) => {
      const x = xAt(idx);
      const y = padT + plotH * (1 - (Number(p.temperature) - minT) / Math.max(1, maxT - minT));
      if (idx === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.stroke();

    // Chu thich
    ctx.font = '12px sans-serif';
    ctx.textAlign = 'left';
    ctx.fillStyle = '#16a34a';
    ctx.fillText('● Nhiệt độ (°C)', padL, height - 6);
    ctx.fillStyle = '#0284c7';
    ctx.fillText('● Độ ẩm (%)', padL + 110, height - 6);
    ctx.fillStyle = '#dc2626';
    ctx.fillText('--- Ngưỡng cảnh báo (' + alertTempMax + '°C)', padL + 205, height - 6);
  }

  return { draw };
})();
