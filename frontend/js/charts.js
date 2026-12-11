'use strict';
/* Chart.js is used when it can be loaded (local copy first, then CDN). Without it, e.g. offline,
   bar charts are drawn with plain HTML so every number stays visible. */
const Charts = (() => {
  const live = {};
  const sources = ['js/vendor/chart.umd.min.js', 'https://cdnjs.cloudflare.com/ajax/libs/Chart.js/4.4.1/chart.umd.min.js'];

  function load(done, i = 0) {
    if (i >= sources.length) return;
    const s = document.createElement('script');
    s.src = sources[i];
    s.onload = () => { Chart.defaults.color = '#a3b3d3'; Chart.defaults.borderColor = '#263a64'; done(); };
    s.onerror = () => load(done, i + 1);
    document.head.append(s);
  }

  function clear(id) {
    if (live[id]) { live[id].destroy(); delete live[id]; }
    const box = document.getElementById(id);
    box.textContent = '';
    return box;
  }

  /** items: [{label, value, color}] ; fmt formats a value for labels and tooltips. */
  function bar(id, items, { log = false, unit, fmt }) {
    const box = clear(id);
    if (!items.length) return;
    if (!window.Chart) {
      const max = Math.max(...items.map(i => i.value));
      const lo = Math.pow(10, Math.floor(Math.log10(Math.min(...items.map(i => i.value)))));
      const width = v => log ? Math.log10(v / lo) / Math.log10(max / lo || 10) : v / max;
      const list = document.createElement('div');
      list.className = 'bars';
      for (const it of items) {
        const row = document.createElement('div');
        const name = document.createElement('span'), track = document.createElement('span'),
              fill = document.createElement('i'), value = document.createElement('span');
        name.textContent = it.label;
        fill.style.width = Math.max(0, width(it.value)) * 100 + '%';
        fill.style.background = it.color;
        value.textContent = fmt(it.value);
        value.className = 'num';
        track.append(fill);
        row.append(name, track, value);
        list.append(row);
      }
      box.append(list);
      return;
    }
    const canvas = document.createElement('canvas');
    box.append(canvas);
    live[id] = new Chart(canvas, {
      type: 'bar',
      data: { labels: items.map(i => i.label), datasets: [{ data: items.map(i => i.value), backgroundColor: items.map(i => i.color) }] },
      options: {
        maintainAspectRatio: false,
        plugins: { legend: { display: false }, tooltip: { callbacks: { label: c => fmt(c.raw) } } },
        scales: { y: { type: log ? 'logarithmic' : 'linear', ...(log ? {} : { beginAtZero: true }), title: { display: true, text: unit } } }
      }
    });
  }

  /** series: [{label, color, points:[{x,y}]}] ; only drawn with Chart.js (a table is always shown too). */
  function growth(id, series) {
    const box = clear(id);
    if (!window.Chart || !series.length) return;
    const canvas = document.createElement('canvas');
    box.append(canvas);
    live[id] = new Chart(canvas, {
      type: 'line',
      data: { datasets: series.map(s => ({ label: s.label, data: s.points, borderColor: s.color, backgroundColor: s.color, borderDash: s.dash })) },
      options: {
        maintainAspectRatio: false, parsing: false,
        scales: {
          x: { type: 'logarithmic', title: { display: true, text: 'Records (n)' } },
          y: { type: 'logarithmic', title: { display: true, text: 'Time (ms)' } }
        }
      }
    });
  }

  return { load, bar, growth };
})();
