(function () {
  const data = window.DASHBOARD_DATA || { regions: [], trend: [], tools: {} };
  const palette = ['#0f766e', '#2563eb', '#d97706', '#db2777', '#7c3aed', '#059669', '#0891b2', '#ea580c'];

  function moneyWan(v) {
    const n = Number(v || 0);
    if (n >= 10000) return (n / 10000).toFixed(1) + ' 万';
    return n.toLocaleString('zh-CN', { maximumFractionDigits: 0 });
  }

  function field(obj, camel, snake) {
    if (!obj) return null;
    if (obj[camel] != null) return obj[camel];
    if (obj[snake] != null) return obj[snake];
    return null;
  }

  // color region dots
  document.querySelectorAll('.compact-table tbody tr').forEach(function (tr, i) {
    const dot = tr.querySelector('.region-dot');
    if (dot) dot.style.background = palette[i % palette.length];
  });

  const regions = Array.isArray(data.regions) ? data.regions : [];
  const regionLabels = regions.map(function (r) { return field(r, 'region', 'region') || '-'; });
  const regionAmounts = regions.map(function (r) { return Number(field(r, 'totalAmount', 'total_amount') || 0); });
  const regionOrders = regions.map(function (r) { return Number(field(r, 'orderCount', 'order_count') || 0); });

  if (document.getElementById('regionBarChart') && typeof Chart !== 'undefined') {
    new Chart(document.getElementById('regionBarChart'), {
      type: 'bar',
      data: {
        labels: regionLabels,
        datasets: [
          {
            label: '销售额',
            data: regionAmounts,
            backgroundColor: regionLabels.map(function (_, i) { return palette[i % palette.length]; }),
            borderRadius: 10,
            maxBarThickness: 56
          },
          {
            label: '订单数',
            data: regionOrders,
            type: 'line',
            yAxisID: 'y1',
            borderColor: '#334155',
            backgroundColor: '#334155',
            tension: 0.35,
            pointRadius: 4
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { position: 'top' },
          tooltip: {
            callbacks: {
              label: function (ctx) {
                if (ctx.dataset.label === '销售额') return '销售额 ' + moneyWan(ctx.raw);
                return '订单 ' + ctx.raw;
              }
            }
          }
        },
        scales: {
          y: {
            ticks: {
              callback: function (v) { return moneyWan(v); }
            },
            grid: { color: 'rgba(148,163,184,.25)' }
          },
          y1: {
            position: 'right',
            grid: { drawOnChartArea: false },
            ticks: { precision: 0 }
          },
          x: { grid: { display: false } }
        }
      }
    });
  }

  const toolsObj = data.tools || {};
  const toolEntries = Object.keys(toolsObj).map(function (k) {
    return { name: k, value: Number(toolsObj[k] || 0) };
  }).sort(function (a, b) { return b.value - a.value; });

  const legend = document.getElementById('toolLegend');
  if (legend) {
    legend.innerHTML = toolEntries.slice(0, 8).map(function (t, i) {
      return '<li><span class="lg-dot" style="background:' + palette[i % palette.length]
        + '"></span><span class="lg-name">' + t.name + '</span><strong>' + t.value + '</strong></li>';
    }).join('') || '<li class="muted">暂无工具调用数据</li>';
  }

  if (document.getElementById('toolPieChart') && typeof Chart !== 'undefined') {
    new Chart(document.getElementById('toolPieChart'), {
      type: 'doughnut',
      data: {
        labels: toolEntries.map(function (t) { return t.name; }),
        datasets: [{
          data: toolEntries.map(function (t) { return t.value; }),
          backgroundColor: toolEntries.map(function (_, i) { return palette[i % palette.length]; }),
          borderWidth: 2,
          borderColor: '#fff',
          hoverOffset: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: '58%',
        plugins: {
          legend: { display: false },
          tooltip: {
            callbacks: {
              label: function (ctx) {
                const total = ctx.dataset.data.reduce(function (a, b) { return a + b; }, 0) || 1;
                const pct = ((ctx.raw / total) * 100).toFixed(1);
                return ctx.label + '：' + ctx.raw + '（' + pct + '%）';
              }
            }
          }
        }
      }
    });
  }

  let trend = Array.isArray(data.trend) ? data.trend.slice() : [];
  trend.reverse();
  const trendLabels = trend.map(function (t) { return field(t, 'month', 'month') || '-'; });
  const trendAmounts = trend.map(function (t) { return Number(field(t, 'totalAmount', 'total_amount') || 0); });

  if (document.getElementById('trendLineChart') && typeof Chart !== 'undefined') {
    new Chart(document.getElementById('trendLineChart'), {
      type: 'line',
      data: {
        labels: trendLabels,
        datasets: [{
          label: '月销售额',
          data: trendAmounts,
          borderColor: '#0f766e',
          backgroundColor: function (ctx) {
            const chart = ctx.chart;
            const { ctx: c, chartArea } = chart;
            if (!chartArea) return 'rgba(15,118,110,.15)';
            const g = c.createLinearGradient(0, chartArea.top, 0, chartArea.bottom);
            g.addColorStop(0, 'rgba(15,118,110,.35)');
            g.addColorStop(1, 'rgba(15,118,110,.02)');
            return g;
          },
          fill: true,
          tension: 0.4,
          pointRadius: 4,
          pointBackgroundColor: '#0f766e',
          borderWidth: 3
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { display: false },
          tooltip: {
            callbacks: {
              label: function (ctx) { return '销售额 ' + moneyWan(ctx.raw); }
            }
          }
        },
        scales: {
          y: {
            ticks: { callback: function (v) { return moneyWan(v); } },
            grid: { color: 'rgba(148,163,184,.25)' }
          },
          x: { grid: { display: false } }
        }
      }
    });
  }
})();
