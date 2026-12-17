(function () {
  const COLORS = ['#22d3ee', '#2dd4bf', '#fbbf24', '#818cf8', '#fb7185'];
  let heatChart, trendChart, agingChart, crmGauge;
  let lastWaterfallSig = '';

  function money(n) {
    const v = Number(n || 0);
    if (v >= 10000) return (v / 10000).toFixed(v >= 100000 ? 1 : 2) + '万';
    return v.toLocaleString('zh-CN', { maximumFractionDigits: 0 });
  }

  function moneyFull(n) {
    return Number(n || 0).toLocaleString('zh-CN', { maximumFractionDigits: 2 });
  }

  function animateValue(el, target, formatter) {
    if (!el) return;
    const end = Number(target || 0);
    const start = Number(el.dataset.val || 0);
    const dur = 700;
    const t0 = performance.now();
    function frame(t) {
      const p = Math.min(1, (t - t0) / dur);
      const eased = 1 - Math.pow(1 - p, 3);
      const cur = start + (end - start) * eased;
      el.textContent = formatter(cur);
      if (p < 1) requestAnimationFrame(frame);
      else el.dataset.val = String(end);
    }
    requestAnimationFrame(frame);
  }

  function tickClock() {
    const el = document.getElementById('ccClock');
    if (el) el.textContent = new Date().toLocaleTimeString('zh-CN', { hour12: false });
  }

  function destroy(c) {
    if (c) try { c.destroy(); } catch (e) {}
  }

  function renderKpi(data) {
    const kpi = data.kpi || {};
    animateValue(document.getElementById('kpiSales'), Number(kpi.salesTotal || 0), money);
    animateValue(document.getElementById('kpiOrders'), Number(kpi.orderCount || 0), function (v) {
      return Math.round(v).toLocaleString();
    });
    animateValue(document.getElementById('kpiAvg'), Number(kpi.avgOrder || 0), money);
    document.getElementById('kpiRegions').textContent = String(kpi.regionCount || 0);
    document.getElementById('kpiTools').textContent = String((data.waterfall || []).length);
    document.getElementById('kpiSalesSub').textContent =
      (data.year || 2026) + '-' + String(data.month || 7).padStart(2, '0') + ' · 全国合计';
    document.getElementById('periodChip').textContent =
      (data.year || 2026) + '-' + String(data.month || 7).padStart(2, '0');
  }

  function renderHeat(heat) {
    const labels = heat.map(function (r) { return r.region; });
    const values = heat.map(function (r) { return Number(r.total_amount || 0); });
    const max = Math.max.apply(null, values.concat([1]));
    destroy(heatChart);
    heatChart = new Chart(document.getElementById('heatChart'), {
      type: 'bar',
      data: {
        labels: labels,
        datasets: [{
          data: values,
          backgroundColor: labels.map(function (_, i) {
            return COLORS[i % COLORS.length] + 'cc';
          }),
          borderColor: labels.map(function (_, i) { return COLORS[i % COLORS.length]; }),
          borderWidth: 1,
          borderRadius: 8,
          barPercentage: 0.55
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false }, tooltip: {
          callbacks: { label: function (ctx) { return moneyFull(ctx.raw) + ' 元'; } }
        }},
        scales: {
          x: {
            ticks: { color: '#94a3b8', font: { size: 11 } },
            grid: { display: false }
          },
          y: {
            ticks: {
              color: '#64748b',
              callback: function (v) { return money(v); }
            },
            grid: { color: 'rgba(148,163,184,.08)' }
          }
        }
      }
    });

    document.getElementById('regionCards').innerHTML = heat.map(function (r, i) {
      const amt = Number(r.total_amount || 0);
      const pct = Math.round((amt / max) * 100);
      return '<div class="cc-region">'
        + '<span class="name" style="color:' + COLORS[i % COLORS.length] + '">' + (r.region || '-') + '</span>'
        + '<div class="bar"><i style="width:' + pct + '%;background:linear-gradient(90deg,'
        + COLORS[i % COLORS.length] + ',' + COLORS[(i + 1) % COLORS.length] + ')"></i></div>'
        + '<span class="amt">' + money(amt) + '</span>'
        + '<span class="meta">' + moneyFull(amt) + ' 元 · ' + (r.order_cnt || 0) + ' 单 · 占比 ' + pct + '%</span>'
        + '</div>';
    }).join('');
  }

  function renderEmployee(emp) {
    const scopes = String(emp.scope || '').split(/[、,，·]/).filter(Boolean);
    document.getElementById('ccEmployee').innerHTML =
      '<div class="cc-avatar">' + (emp.avatar || 'OA') + '</div>'
      + '<div>'
      + '<p class="name">' + (emp.name || '小办') + '</p>'
      + '<div class="title">' + (emp.title || '智能办公数字员工') + '</div>'
      + '<div class="motto">' + (emp.motto || '') + '</div>'
      + '<div class="scope">' + scopes.map(function (s) {
        return '<span style="display:inline-block;margin:2px 4px 2px 0;padding:2px 8px;border-radius:999px;'
          + 'background:rgba(34,211,238,.08);border:1px solid rgba(34,211,238,.2);font-size:.72rem">'
          + s.trim() + '</span>';
      }).join('') + '</div>'
      + '</div>';
  }

  function renderTrend(trend) {
    const rows = (trend || []).slice().reverse();
    destroy(trendChart);
    trendChart = new Chart(document.getElementById('trendChart'), {
      type: 'line',
      data: {
        labels: rows.map(function (t) { return t.month; }),
        datasets: [{
          label: '销售额',
          data: rows.map(function (t) { return Number(t.totalAmount || t.total_amount || 0); }),
          borderColor: '#22d3ee',
          backgroundColor: 'rgba(34,211,238,.15)',
          fill: true,
          tension: 0.35,
          pointRadius: 3,
          pointBackgroundColor: '#67e8f9'
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: {
          x: { ticks: { color: '#64748b', font: { size: 10 } }, grid: { display: false } },
          y: {
            ticks: { color: '#64748b', callback: function (v) { return money(v); }, font: { size: 10 } },
            grid: { color: 'rgba(148,163,184,.08)' }
          }
        }
      }
    });
  }

  function renderAlerts(alerts) {
    const list = alerts || [];
    document.getElementById('alertCount').textContent = list.length + ' 条';
    document.getElementById('alertList').innerHTML = list.map(function (a) {
      return '<li>' + a + '</li>';
    }).join('') || '<li>当前无预警</li>';
  }

  function renderWaterfall(rows) {
    const list = rows || [];
    document.getElementById('wfCount').textContent = list.length + ' 条';
    const sig = list.map(function (r) { return r.request_id + r.tool_name + r.created_at; }).join('|');
    if (sig === lastWaterfallSig) return;
    lastWaterfallSig = sig;
    const box = document.getElementById('waterfall');
    box.innerHTML = list.map(function (r, i) {
      const ok = r.success === 1 || r.success === true || r.success === '1';
      const time = String(r.created_at || '').replace('T', ' ').slice(11, 19) || '--:--:--';
      return '<div class="cc-row' + (ok ? '' : ' fail') + '" style="animation-delay:' + (i * 0.02) + 's">'
        + '<span class="badge">' + (ok ? 'OK' : 'FAIL') + '</span>'
        + '<span class="tool" title="' + (r.tool_name || '') + '">' + (r.tool_name || '-') + '</span>'
        + '<span class="params" title="' + (r.params_summary || '') + '">' + (r.params_summary || '—') + '</span>'
        + '<span class="ms">' + (r.duration_ms || 0) + 'ms</span>'
        + '</div>';
    }).join('') || '<div class="cc-row"><span class="params">暂无工具调用，去对话触发 Agent 后这里会涌入瀑布流</span></div>';
  }

  function renderErp(erp) {
    erp = erp || {};
    const buckets = erp.agingBuckets || [];
    destroy(agingChart);
    agingChart = new Chart(document.getElementById('agingChart'), {
      type: 'doughnut',
      data: {
        labels: buckets.map(function (b) { return b.bucket; }),
        datasets: [{
          data: buckets.map(function (b) { return Number(b.amount || 0); }),
          backgroundColor: ['#22d3ee', '#2dd4bf', '#fbbf24', '#fb7185'],
          borderWidth: 0
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: '68%',
        plugins: { legend: { position: 'right', labels: { color: '#94a3b8', boxWidth: 10, font: { size: 10 } } } }
      }
    });
    document.getElementById('erpMetrics').innerHTML =
      '<span>超期 <strong>' + money(erp.overdueAmount) + '</strong></span>'
      + '<span>笔数 <strong>' + (erp.overdueBills || 0) + '</strong></span>';
  }

  function renderCrm(crm) {
    crm = crm || {};
    document.getElementById('crmCards').innerHTML =
      '<div class="cell"><span>在途商机</span><b>' + (crm.openOpportunities || 0) + '</b></div>'
      + '<div class="cell"><span>管道金额</span><b>' + money(crm.pipelineAmount) + '</b></div>'
      + '<div class="cell"><span>赢单率</span><b>' + Math.round((crm.winRate || 0) * 100) + '%</b></div>'
      + '<div class="cell"><span>主阶段</span><b style="font-size:.9rem">' + (crm.topStage || '-') + '</b></div>';

    const rate = Math.round((crm.winRate || 0) * 100);
    destroy(crmGauge);
    crmGauge = new Chart(document.getElementById('crmGauge'), {
      type: 'doughnut',
      data: {
        labels: ['赢单', '其余'],
        datasets: [{
          data: [rate, 100 - rate],
          backgroundColor: ['#2dd4bf', 'rgba(148,163,184,.15)'],
          borderWidth: 0
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: '75%',
        plugins: { legend: { display: false }, tooltip: { enabled: false } }
      }
    });
  }

  function renderRank(elId, rows, nameKey, amtKey) {
    const el = document.getElementById(elId);
    const list = rows || [];
    el.innerHTML = list.map(function (r, i) {
      const name = r[nameKey] || r.productName || r.customer_name || '-';
      const amt = r[amtKey] || r.totalAmount || r.total_amount || 0;
      return '<div class="item"><span class="idx">' + (i + 1) + '</span>'
        + '<span>' + name + '</span>'
        + '<span class="amt">' + money(amt) + '</span></div>';
    }).join('') || '<div class="item"><span class="params">暂无数据</span></div>';
  }

  function renderAttendance(att) {
    att = att || {};
    document.getElementById('attCards').innerHTML =
      '<div class="cell"><b>' + (att.todayPresent || 0) + '</b><span>今日出勤</span></div>'
      + '<div class="cell"><b>' + (att.lateCount || 0) + '</b><span>迟到</span></div>'
      + '<div class="cell"><b>' + (att.leaveCount || 0) + '</b><span>请假</span></div>'
      + '<div class="cell"><b>' + (att.overtimeHours || 0) + 'h</b><span>加班</span></div>';
  }

  async function load() {
    try {
      const res = await fetch('/api/experience/command-center?year=2026&month=7');
      const data = await res.json();
      renderKpi(data);
      renderHeat(data.heatmap || []);
      renderEmployee(data.employee || {});
      renderTrend(data.trend || []);
      renderAlerts(data.alerts || []);
      renderWaterfall(data.waterfall || []);
      const cs = data.crossSystem || {};
      renderErp(cs.erp || {});
      renderCrm(cs.crm || {});
      renderAttendance(cs.attendance || {});
      renderRank('topCustomers', data.topCustomers, 'customer_name', 'total_amount');
      renderRank('topProducts', data.topProducts, 'productName', 'totalAmount');
      document.getElementById('ccSub').textContent = '已同步 · ' + new Date().toLocaleTimeString('zh-CN', { hour12: false });
      document.getElementById('ccFootHint').textContent =
        '热力 ' + (data.heatmap || []).length + ' 区 · 瀑布 '
        + (data.waterfall || []).length + ' 条 · 自动刷新 12s';
    } catch (e) {
      document.getElementById('ccSub').textContent = '同步失败';
    }
  }

  document.getElementById('ccRefresh').addEventListener('click', function () {
    lastWaterfallSig = '';
    load();
  });
  tickClock();
  setInterval(tickClock, 1000);
  load();
  setInterval(load, 12000);
})();
