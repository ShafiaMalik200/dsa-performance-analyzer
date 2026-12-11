'use strict';
const ALGOS = [
  { key: 'bubble', name: 'Bubble Sort', best: 'O(n)', avg: 'O(n²)', worst: 'O(n²)', space: 'O(1)', stable: true, quad: true,
    short: 'Swaps neighbouring records until a pass needs no swaps.',
    how: 'Compare each adjacent pair and swap it if it is out of order. After every pass the largest remaining value has moved to the end. If a pass makes no swap, the data is sorted.' },
  { key: 'selection', name: 'Selection Sort', best: 'O(n²)', avg: 'O(n²)', worst: 'O(n²)', space: 'O(1)', stable: false, quad: true,
    short: 'Picks the smallest remaining record and puts it in place.',
    how: 'Scan the unsorted part for the minimum and swap it to the front of that part. It always scans everything, but makes very few swaps.' },
  { key: 'insertion', name: 'Insertion Sort', best: 'O(n)', avg: 'O(n²)', worst: 'O(n²)', space: 'O(1)', stable: true, quad: true,
    short: 'Inserts each record into the sorted part on its left.',
    how: 'Take the next record, shift larger records one step right, and drop it into the gap. It is very quick on data that is already nearly sorted.' },
  { key: 'merge', name: 'Merge Sort', best: 'O(n log n)', avg: 'O(n log n)', worst: 'O(n log n)', space: 'O(n)', stable: true, quad: false,
    short: 'Splits the data in half, sorts each half, then merges them.',
    how: 'Divide until each part has one record, then merge sorted parts by repeatedly taking the smaller front record. It needs a second array.' },
  { key: 'quick', name: 'Quick Sort', best: 'O(n log n)', avg: 'O(n log n)', worst: 'O(n²)', space: 'O(log n)', stable: false, quad: false,
    short: 'Partitions around a pivot value, then sorts each side.',
    how: 'Choose a pivot (median of first, middle and last) and split records into smaller, equal and larger groups. Records equal to the pivot are finished at once, which helps with many repeated values.' },
  { key: 'heap', name: 'Heap Sort', best: 'O(n log n)', avg: 'O(n log n)', worst: 'O(n log n)', space: 'O(1)', stable: false, quad: false,
    short: 'Builds a max-heap and removes the largest record repeatedly.',
    how: 'Arrange the array as a heap where every parent is at least as large as its children. Swap the top to the end, shrink the heap and repair it.' }
];
const FAST = '#5fd4e6', SLOW = '#ffb454';
const $ = s => document.querySelector(s);
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const num = v => Number(v).toLocaleString('en-US');
const colour = a => a.quad ? SLOW : FAST;

function time(ns) {
  if (ns == null) return '–';
  if (ns < 1e3) return ns.toFixed(ns < 100 ? 1 : 0) + ' ns';
  if (ns < 1e6) return (ns / 1e3).toFixed(2) + ' µs';
  if (ns < 1e9) return (ns / 1e6).toFixed(3) + ' ms';
  return (ns / 1e9).toFixed(3) + ' s';
}

let dataset = null, results = null, job = null, versions = '', sortedFrom = 0, serverUp = true;

async function api(path, options = {}) {
  if (options.method === 'POST') options.headers = { 'X-DSA': '1' };
  let res;
  try { res = await fetch(path, options); }
  catch { throw new Error('Cannot reach the server. Start it with web.bat, then reload this page.'); }
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(body.error || 'Request failed (' + res.status + ')');
  return body;
}

let toastTimer;
function toast(message, error) {
  const t = $('#toast');
  t.textContent = message;
  t.className = error ? 'error' : '';
  t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.hidden = true, error ? 9000 : 4500);
}
const fail = e => toast(e.message, true);

const table = (head, rows, numeric = [], rowClass = () => '') =>
  `<table><thead><tr>${head.map((h, i) => `<th class="${numeric.includes(i) ? 'num' : ''}">${esc(h)}</th>`).join('')}</tr></thead><tbody>${
    rows.map((r, n) => `<tr class="${rowClass(n)}">${r.map((c, i) => `<td class="${numeric.includes(i) ? 'num' : ''}">${esc(c)}</td>`).join('')}</tr>`).join('')}</tbody></table>`;
const facts = list => list.map(([k, v, small]) => `<div><dt>${esc(k)}</dt><dd>${esc(v)}${small ? `<small>${esc(small)}</small>` : ''}</dd></div>`).join('');

const measured = name => results?.algorithms.find(a => a.name === name);
const completed = () => ALGOS.map(a => ({ ...a, r: measured(a.name) })).filter(a => a.r?.status === 'COMPLETED');
const extremes = () => {
  const done = completed();
  if (!done.length) return null;
  return { done, fast: done.reduce((x, y) => y.r.avgSortNanos < x.r.avgSortNanos ? y : x),
           slow: done.reduce((x, y) => y.r.avgSortNanos > x.r.avgSortNanos ? y : x) };
};
const running = () => job?.state === 'RUNNING';

function runStatus() {
  if (running()) return 'Running';
  if (job && (results || job.state !== 'COMPLETED')) return { COMPLETED: 'Completed', FAILED: 'Failed', CANCELLED: 'Cancelled' }[job.state];
  return results ? 'Completed' : 'Not run yet';
}

function renderOverview() {
  const done = completed();
  const top = done.length ? Math.max(5, ...done.map(a => Math.ceil(Math.log10(a.r.avgSortNanos / 1e6)))) : 5;
  const bottom = done.length ? Math.min(0, ...done.map(a => Math.floor(Math.log10(a.r.avgSortNanos / 1e6)))) : 0;
  const pos = ms => (Math.log10(ms) - bottom) / (top - bottom) * 100;
  const label = p => p < 0 ? Math.pow(10, p).toFixed(-p) + ' ms' : p < 3 ? Math.pow(10, p) + ' ms' : Math.pow(10, p - 3) + ' s';
  $('#race').style.setProperty('--step', 100 / (top - bottom) + '%');
  $('#race').innerHTML = ALGOS.map(a => {
    const r = measured(a.name), ok = r?.status === 'COMPLETED';
    const x = ok ? pos(r.avgSortNanos / 1e6) : 0;
    return `<div class="row"><span>${a.name}</span><span class="track ${a.quad ? 'slow' : 'fast'}">${ok ? `<i style="width:${x}%"></i><b style="left:${x}%"></b>` : ''}</span><span class="num">${ok ? time(r.avgSortNanos) : 'Not run'}</span></div>`;
  }).join('') + `<div class="axis">${Array.from({ length: top - bottom + 1 }, (_, i) => `<span style="left:${i / (top - bottom) * 100}%">${label(bottom + i)}</span>`).join('')}</div>`;

  const e = extremes(), partial = e && e.done.length < 6 ? `Among ${e.done.length} of 6 measured` : '';
  $('#facts').innerHTML = facts([
    ['Dataset', dataset?.fileName ?? 'Not loaded'],
    ['Total records', dataset?.loaded ? num(dataset.rows) : '–'],
    ['Total columns', dataset?.columns ?? '–'],
    ['Sorting algorithms', 6], ['Searching algorithms', 2],
    ['Fastest sort', e ? e.fast.name : 'Not measured', e ? time(e.fast.r.avgSortNanos) + (partial ? '. ' + partial : '') : ''],
    ['Slowest sort', e ? e.slow.name : 'Not measured', e ? time(e.slow.r.avgSortNanos) + (partial ? '. ' + partial : '') : ''],
    ['Latest benchmark', runStatus(), results ? new Date(results.generatedAt).toLocaleString() : '']
  ]);
}

function renderDataset() {
  const d = dataset;
  if (!d) return;
  $('#reset').hidden = d.usingOriginal && d.loaded;
  $('#dsName').textContent = d.loaded ? d.fileName : 'No dataset loaded';
  $('#dsStatus').className = 'status ' + (d.loaded ? 'ok' : 'bad');
  $('#dsStatus').textContent = d.loaded
    ? `Validation passed: every record has ${d.columns} columns and a whole-number Quantity.${d.usingOriginal ? '' : ' This is an uploaded copy.'}`
    : d.error;
  if (!d.loaded) { $('#dsFacts').innerHTML = $('#preview').innerHTML = ''; return; }
  $('#dsFacts').innerHTML = facts([
    ['Total records', num(d.rows)], ['Columns', d.columns, d.columnNames.join(', ')],
    ['Sort and search column', d.sortColumn, `column ${d.sortColumnIndex + 1}, numeric`],
    ['Quantity range', `${num(d.minQuantity)} to ${num(d.maxQuantity)}`],
    ['Negative / zero / positive', `${num(d.negativeCount)} / ${num(d.zeroCount)} / ${num(d.positiveCount)}`],
    ['Distinct quantities', num(d.distinctQuantities), `most frequent: ${d.mostFrequentQuantity} (${num(d.mostFrequentCount)} records)`],
    ['File size', (d.fileSizeBytes / 1048576).toFixed(1) + ' MB']
  ]);
  $('#preview').innerHTML = table(d.columnNames, d.preview);
}

function renderAlgoCards() {
  for (const a of ALGOS) {
    const card = document.getElementById('card-' + a.key), r = measured(a.name);
    const active = running() && job.algorithms.includes(a.name);
    const current = active && job.current === a.name, finished = active && job.finished.includes(a.name);
    let state = 'Not run', cls = '';
    if (current) { state = job.fraction >= 0 ? `Running, about ${Math.round(job.fraction * 100)}%` : 'Running'; cls = 'run'; }
    else if (finished) { state = 'Done, waiting for the run to finish'; cls = 'run'; }
    else if (active) { state = 'Queued'; cls = 'run'; }
    else if (r) { state = r.status === 'COMPLETED' ? 'Sorted and verified' : r.status.replace('_', ' ').toLowerCase(); cls = r.status === 'COMPLETED' ? 'ok' : 'bad'; }
    const ok = r?.status === 'COMPLETED';
    card.querySelector('.tag').className = 'tag ' + cls;
    card.querySelector('.tag').textContent = state;
    card.querySelector('.time').textContent = ok ? time(r.avgSortNanos) : '–';
    card.querySelector('.meta').textContent = ok
      ? `${num(results.dataset.rows)} records by Quantity. ${r.runs > 1 ? `Average of ${r.runs} runs.` : 'Single run.'}` : 'Sort key: Quantity';
    const bar = card.querySelector('progress');
    bar.hidden = !current;
    if (current && job.fraction >= 0) bar.value = job.fraction; else bar.removeAttribute('value');
    card.querySelector('a').setAttribute('aria-disabled', String(!ok || running()));
  }
  document.querySelectorAll('.run, [data-search] button, #reset, #upload, #sortedPrev, #sortedNext').forEach(b => b.disabled = running() || !dataset?.loaded && !['reset', 'upload'].includes(b.id));
  $('#uploadLabel').setAttribute('aria-disabled', String(running()));
}

function renderPerformance() {
  const e = extremes();
  $('#perfEmpty').hidden = !!e;
  $('#perfBody').hidden = !e;
  if (!e) return;
  $('#extremes').innerHTML = [['Fastest', e.fast], ['Slowest', e.slow]].map(([t, a]) =>
    `<div class="panel"><h2>${t}</h2><span class="big ${a.quad ? 'slow' : 'fast'}">${a.name}</span>${time(a.r.avgSortNanos)}</div>`).join('');
  const log = $('#scale').value === 'log';
  $('#scaleNote').textContent = log
    ? 'Logarithmic axis: each major gridline is 10 times the one below, so bar sizes are not proportional to time.'
    : 'Linear axis from zero: bar sizes are proportional to time, so millisecond results are barely visible next to seconds.';
  const bars = (list, div) => list.map(a => ({ label: a.name, value: a.r.avgSortNanos / div, color: colour(a) }));
  Charts.bar('chartAll', bars(e.done, 1e6), { log, unit: 'Time (ms)', fmt: v => time(v * 1e6) });
  Charts.bar('chartFast', bars(e.done.filter(a => !a.quad), 1e6), { unit: 'Time (ms)', fmt: v => v.toFixed(3) + ' ms' });
  Charts.bar('chartSlow', bars(e.done.filter(a => a.quad), 1e9), { unit: 'Time (s)', fmt: v => v.toFixed(3) + ' s' });

  $('#perfTable').innerHTML = table(['Algorithm', 'Average time', 'Fastest run', 'Runs', 'Times the fastest', 'Best', 'Average', 'Worst', 'Space'],
    e.done.map(a => [a.name, time(a.r.avgSortNanos), time(a.r.minSortNanos), a.r.runs,
      '×' + (a.r.avgSortNanos / e.fast.r.avgSortNanos).toFixed(1), a.best, a.avg, a.worst, a.space]), [1, 2, 3, 4]);

  const dash = { 'Selection Sort': [6, 4], 'Insertion Sort': [2, 3], 'Quick Sort': [6, 4], 'Heap Sort': [2, 3] };
  $('#growthNote').textContent = window.Chart
    ? 'Best time on growing slices of the data. Both axes are logarithmic, so a steeper line means faster growth.'
    : 'Best time on growing slices of the data. Chart.js could not be loaded (offline?), so only the table is shown and the bars above are drawn without it.';
  const sc = results.scaling;
  Charts.growth('chartGrowth', sc.map(s => ({ label: s.algorithm, color: colour(ALGOS.find(a => a.name === s.algorithm)), dash: dash[s.algorithm],
    points: s.points.filter(p => p.nanos > 0).map(p => ({ x: p.n, y: p.nanos / 1e6 })) })));
  $('#growthTable').innerHTML = sc.length ? table(['Algorithm', ...sc[0].points.map(p => 'n = ' + num(p.n)), 'Exponent k'],
    sc.map(s => [s.algorithm, ...s.points.map(p => p.nanos > 0 ? time(p.nanos) : '–'), s.fittedExponent?.toFixed(2) ?? '–']),
    sc[0].points.map((_, i) => i + 1).concat(sc[0].points.length + 1)) : '';

  const notes = [];
  if (e.done.length < 6) notes.push(`Only ${e.done.length} of the 6 algorithms have been measured. Run the others for a full comparison.`);
  if (e.done.length > 1) notes.push(`${e.fast.name} was fastest. ${e.slow.name} took ${num(Math.round(e.slow.r.avgSortNanos / e.fast.r.avgSortNanos * 10) / 10)} times as long.`);
  const f = e.done.filter(a => !a.quad), s = e.done.filter(a => a.quad);
  if (f.length && s.length) {
    const ratio = Math.min(...s.map(a => a.r.avgSortNanos)) / Math.max(...f.map(a => a.r.avgSortNanos));
    if (ratio > 1) notes.push(`Even the quickest O(n²) sort took ${num(Math.round(ratio))} times as long as the slowest O(n log n) sort.`);
  }
  if (f.length > 1) notes.push('The O(n log n) sorts finish in milliseconds. Small gaps between them can change from run to run (JIT compiler, memory clean-up, other programs).');
  if (s.length) notes.push('Each O(n²) sort is timed once, so treat its figure as a single sample.');
  if (results.dataset.distinctQuantities < results.dataset.rows / 10) notes.push(`There are only ${num(results.dataset.distinctQuantities)} distinct quantities in ${num(results.dataset.rows)} records. Quick Sort's three-way partition benefits from this.`);
  const times = Object.values(results.dashboard?.measuredAt ?? {});
  if (new Set(times).size > 1) notes.push('These timings come from separate runs. For the fairest comparison use Run all six.');
  $('#observations').innerHTML = notes.map(n => `<li>${esc(n)}</li>`).join('');
}

async function renderReports() {
  const r = results;
  $('#runInfo').innerHTML = r ? facts([
    ['Generated', new Date(r.generatedAt).toLocaleString()], ['Java', r.environment.javaVersion, r.environment.os],
    ['CPU cores', r.environment.availableProcessors], ['File read time', time(r.timing.readNanos)],
    ['Total run time', time(r.timing.totalWallNanos), 'latest run only'],
    ['Search cross-check', r.search ? (r.search.crossCheckPassed ? 'Passed' : 'Failed') : 'Not run', r.search ? `${r.search.crossCheckKeys} keys` : '']
  ]) : facts([['Latest run', 'No results yet']]);
  $('#resultsTable').innerHTML = r ? table(['Algorithm', 'Status', 'Average', 'Write CSV', 'Sorted', 'Records preserved', 'Stable (observed)', 'Measured at'],
    r.algorithms.map(a => [a.name, a.status, a.status === 'COMPLETED' ? time(a.avgSortNanos) : '–', time(a.writeNanos),
      a.sortedByQuantity ? 'Yes' : 'No', a.permutationOk ? 'Yes' : 'No', a.stableObserved ? 'Yes' : 'No',
      new Date(r.dashboard?.measuredAt[a.name] ?? r.generatedAt).toLocaleString()]), [2, 3]) : '<p class="note">Run a benchmark to see results here.</p>';
  const { files } = await api('/api/files');
  $('#zip').setAttribute('aria-disabled', String(running() || !files.some(f => f.available && f.name.startsWith('sorted_'))));
  $('#files').innerHTML = '<table><tbody>' + files.map(f => `<tr><td>${esc(f.name)}</td><td class="num">${f.available ? num(Math.ceil(f.bytes / 1024)) + ' KB' : 'Not generated'}</td><td class="num">${
    f.available && !running() ? `<a href="/api/download/${esc(f.name)}" download>Download</a>` : ''}</td></tr>`).join('') + '</tbody></table>';
  const rep = files.find(f => f.name === 'benchmark_report.txt');
  $('#report').textContent = rep.available && !running() ? await (await fetch('/api/download/benchmark_report.txt')).text() : 'No report available.';
}

async function showSorted(from, highlight) {
  if (!dataset?.loaded || running()) return;
  const p = await api(`/api/sorted?from=${from}&limit=15`);
  sortedFrom = p.from;
  $('#sortedNote').textContent = `Rows ${num(p.from + 1)} to ${num(p.from + p.rows.length)} of ${num(p.total)}, ordered by Quantity with the project's Merge Sort in ${time(p.sortNanos)}.`;
  $('#sortedTable').innerHTML = table(['Row', ...p.columnNames], p.rows.map((r, i) => [p.from + i + 1, ...r]), [0],
    i => highlight && p.from + i >= highlight[0] && p.from + i <= highlight[1] ? 'hit' : '');
}

function renderSearch(type, r) {
  const list = [['Result', r.found ? 'Found' : 'Not found', `Quantity ${r.key}`], ['Matching records', num(r.matchCount)],
    ['This search took', time(r.nanos)], ['Average search time', time(r.averageNanos), `locate only, ${num(r.repeats)} repeats`],
    ['Key comparisons', r.comparisons, type === 'binary' && r.found ? `plus ${r.rangeComparisons} to find all duplicates` : '']];
  if (type === 'binary' && r.found) list.push(['Positions in sorted data', `${num(r.firstPosition + 1)} to ${num(r.lastPosition + 1)}`]);
  if (type === 'bst') list.push(['Tree height', r.bstHeight], ['Distinct keys', num(r.bstDistinctKeys)], ['Tree built in', time(r.bstBuildNanos), `${num(r.bstRecords)} records`]);
  document.getElementById('res-' + type).innerHTML = `<dl class="facts">${facts(list)}</dl>` +
    (r.found ? `<p class="note">First ${r.matches.length} of ${num(r.matchCount)} matching records</p><div class="scroll">${table(r.columnNames, r.matches)}</div>` : '');
}

function renderAll() {
  renderOverview(); renderAlgoCards(); renderPerformance(); renderReports().catch(fail);
}

async function refresh() {
  dataset = await api('/api/dataset');
  results = dataset.loaded ? (await api('/api/results')).results : null;
  renderDataset(); renderAll();
}

function renderJob() {
  $('#jobbar').hidden = !running();
  if (!running()) return;
  const total = job.algorithms.length;
  $('#jobTitle').textContent = job.cancelRequested ? 'Cancelling…' : job.current ? `Sorting with ${job.current}` : job.phase;
  $('#jobDetail').textContent = `${job.finished.length} of ${total} sorted, ${(job.elapsedNanos / 1e9).toFixed(0)} s elapsed`;
  $('#jobProgress').value = Math.min(1, (job.finished.length + Math.max(0, job.fraction)) / total);
}

async function poll() {
  try {
    const s = await api('/api/status');
    const wasRunning = running(), previous = versions;
    job = s.job;
    versions = s.datasetVersion + '/' + s.resultsVersion;
    $('#server').textContent = 'Java server connected';
    $('#server').className = 'server';
    const changed = previous !== versions || wasRunning !== running() || !serverUp;
    serverUp = true;
    renderJob();
    if (changed) {
      if (previous.split('/')[0] !== String(s.datasetVersion)) {
        $('#res-binary').innerHTML = $('#res-bst').innerHTML = $('#sortedTable').innerHTML = $('#sortedNote').textContent = '';
        sortedFrom = 0;
      }
      await refresh();
      if (location.hash === '#search') await showSorted(sortedFrom);
      if (wasRunning && !running()) toast(job.message, job.state !== 'COMPLETED');
    } else if (running()) { renderAlgoCards(); renderOverview(); }
  } catch (e) {
    serverUp = false;
    $('#server').textContent = 'Server not reachable. Start web.bat.';
    $('#server').className = 'server down';
  }
  clearTimeout(poll.timer);
  poll.timer = setTimeout(poll, running() ? 700 : 4000);
}

function navigate() {
  const id = document.getElementById(location.hash.slice(1))?.tagName === 'SECTION' ? location.hash.slice(1) : 'overview';
  document.querySelectorAll('section').forEach(s => s.classList.toggle('on', s.id === id));
  document.querySelectorAll('nav a').forEach(a => a.hash === '#' + id ? a.setAttribute('aria-current', 'page') : a.removeAttribute('aria-current'));
  window.scrollTo(0, 0);
  if (id === 'search') showSorted(sortedFrom).catch(fail);
  if (id === 'performance') renderPerformance();
}

// ---------------------------------------------------------------- setup
$('#algos').innerHTML = ALGOS.map(a => `<article class="panel algo ${a.quad ? 'slow' : 'fast'}" id="card-${a.key}">
  <h3>${a.name}</h3><p class="note">${a.short}</p>
  <p class="note">Time ${a.avg} average, ${a.worst} worst. Space ${a.space}.</p>
  <span class="time">–</span><span class="tag">Not run</span><progress max="1" hidden></progress><span class="note meta"></span>
  <div class="actions"><button class="btn run" data-run="${a.key}">Run</button>
  <a class="btn ghost" aria-disabled="true" href="/api/download/sorted_${a.key}_sort.csv" download>Download sorted CSV</a></div></article>`).join('');

$('#learnTable').innerHTML = table(['Method', 'Best', 'Average', 'Worst', 'Extra space', 'Stable'],
  ALGOS.map(a => [a.name, a.best, a.avg, a.worst, a.space, a.stable ? 'Yes' : 'No']).concat([
    ['Binary Search', 'O(1)', 'O(log n)', 'O(log n)', 'O(1)', '–'],
    ['BST search', 'O(1)', 'O(log k) if balanced', 'O(k)', 'O(1) to search, O(n) for the tree', '–']]));
$('#learnCards').innerHTML = ALGOS.map(a => [a.name, a.how]).concat([
  ['Binary Search', 'Works only on sorted data. Look at the middle record: if its value is too small, continue in the right half, otherwise the left. With duplicates, two more binary searches find the first and last match.'],
  ['Binary Search Tree', 'Smaller keys go left and larger keys go right. This project keeps one node per distinct Quantity (k nodes), each holding all its records. The tree is not self-balancing, so its height depends on insertion order.']
]).map(([n, h]) => `<article class="panel"><h3>${n}</h3><p class="note">${h}</p></article>`).join('');

document.addEventListener('click', async ev => {
  const run = ev.target.closest('[data-run]');
  if (!run || run.disabled) return;
  document.querySelectorAll('.run').forEach(b => b.disabled = true); // no double submission
  try {
    await api('/api/sort?algorithm=' + run.dataset.run, { method: 'POST' });
    toast('Benchmark started');
  } catch (e) { fail(e); renderAlgoCards(); }
  poll();
});
$('#cancel').onclick = () => api('/api/cancel', { method: 'POST' })
  .then(() => toast('Cancel requested. O(n²) sorts stop at once; fast sorts simply finish.')).catch(fail);
$('#upload').onchange = async ev => {
  const file = ev.target.files[0];
  if (!file) return;
  toast('Uploading and validating ' + file.name + '…');
  try {
    await api('/api/dataset/upload?name=' + encodeURIComponent(file.name), { method: 'POST', body: file });
    toast('Dataset accepted. Run the algorithms to get results for it.');
  } catch (e) { fail(e); }
  ev.target.value = '';
  poll();
};
$('#uploadLabel').onkeydown = ev => { if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); $('#upload').click(); } };
$('#reset').onclick = () => api('/api/dataset/reset', { method: 'POST' }).then(poll).catch(fail);
document.querySelectorAll('[data-search]').forEach(form => form.onsubmit = async ev => {
  ev.preventDefault();
  const type = form.dataset.search, key = form.elements.key.value.trim(), button = form.querySelector('button');
  const out = document.getElementById('res-' + type);
  if (!/^-?\d+$/.test(key)) {
    out.innerHTML = '';
    return toast(key ? 'Quantity must be a whole number, such as 6 or -1.' : 'Enter a Quantity value to search for.', true);
  }
  button.disabled = true;
  out.innerHTML = '<p class="note">Searching…</p>';
  try {
    const r = await api(`/api/search/${type}?key=${key}`);
    renderSearch(type, r);
    if (type === 'binary' && r.found) await showSorted(r.firstPosition, [r.firstPosition, r.lastPosition]);
  } catch (e) { out.innerHTML = ''; fail(e); }
  button.disabled = false;
});
$('#sortedPrev').onclick = () => showSorted(sortedFrom - 15).catch(fail);
$('#sortedNext').onclick = () => showSorted(sortedFrom + 15).catch(fail);
$('#scale').onchange = renderPerformance;
window.onhashchange = navigate;
navigate();
poll();
Charts.load(renderPerformance);
