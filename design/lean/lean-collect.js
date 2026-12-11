// Collect: the proposal only. collect.html keeps the data and the screen of today and hands over to these
// functions when window.LEAN is set. Invented data only.
const LeanCollect = (() => {
  const esc = (t) => t.replace(/"/g, '&quot;');
  const tip = (text, reach = true) => `data-tip="${esc(text)}"${reach ? ' tabindex="0"' : ''}`;
  // Nothing inside a row or a table cell is a Tab stop: the list is one stop, its bubbles open on hover and tap.
  const still = (html) => html.replace(/ tabindex="0"/g, '');
  const DRY = 'A dry run only searches and counts: it saves nothing.';
  const CHEVRON = '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4"/></svg>';

  // ---------- The address ----------
  // Each view keeps its own state in the query: Runs `run`, Raw `status`, `source` and `q`, Duplicates `pair`,
  // `verdict` and `state=none`. What belongs to another view leaves the address with it.
  const OWN = ['run', 'status', 'source', 'q', 'pair', 'verdict', 'state'];
  const query = () => new URLSearchParams(location.search);
  function setQuery(own) {
    const p = query();
    for (const k of OWN) p.delete(k);
    for (const [k, v] of Object.entries(own)) if (v !== '' && v !== null && v !== undefined) p.set(k, v);
    const s = p.toString();
    history.replaceState(history.state, '', `${location.pathname}${s ? '?' + s : ''}${location.hash}`);
  }
  // Under 1180px the pane stands under the list; under 900px it opens inside the list, under the picked row.
  const stacked = matchMedia('(max-width: 1179px)');
  const phone = matchMedia('(max-width: 899px)');

  // ---------- A list of rows with one pane, as Review has it ----------
  // The list is one Tab stop: the current row takes it, the arrows, j / k, Home and End move it.
  function rowList(sheet, onPick) {
    const rows = [...sheet.querySelectorAll('.listcol .row')];
    const pane = sheet.querySelector('#pane');
    const slot = document.createElement('li');
    slot.className = 'pane-slot';
    slot.setAttribute('role', 'none');
    let current = 0;
    const pick = (i, how = {}) => {
      current = Math.max(0, Math.min(rows.length - 1, i));
      rows.forEach((li, n) => { li.classList.toggle('is-current', n === current); li.tabIndex = n === current ? 0 : -1; });
      onPick(Number(rows[current].dataset.i));
      if (phone.matches) { slot.append(pane); rows[current].after(slot); } else if (pane.parentElement !== sheet) sheet.append(pane);
      pane.scrollTop = 0;
      if (how.focus) rows[current].focus({ preventScroll: true });
      if (how.key) rows[current].scrollIntoView({ block: 'nearest' });
      else if (how.tap && stacked.matches) (phone.matches ? rows[current] : pane).scrollIntoView({ block: 'start' });
    };
    sheet.querySelector('.listcol').addEventListener('click', (e) => {
      const li = e.target.closest('.row');
      if (li) pick(rows.indexOf(li), { tap: !e.target.closest('[data-tip]') });
    });
    sheet.querySelector('.listcol').addEventListener('keydown', (e) => {
      if (!e.target.closest('.row') || e.metaKey || e.ctrlKey || e.altKey) return;
      const to = { ArrowDown: current + 1, j: current + 1, ArrowUp: current - 1, k: current - 1, Home: 0, End: rows.length - 1 }[e.key];
      if (to === undefined) return;
      e.preventDefault();
      pick(to, { focus: true, key: true });
    });
    return { pick: (dataIndex, how) => pick(Math.max(0, rows.findIndex((li) => Number(li.dataset.i) === dataIndex)), how) };
  }

  // ---------- Side: the sources of today and one folded hint ----------
  // The same rows as "Sources today" of Digest: a healthy source is its check mark and numbers, a deviation is text.
  const SOURCES = [
    { name: 'jobs.ch', st: 'ok', used: 212, limit: 400 },
    { name: 'swissdevjobs', st: 'ok', used: 1, limit: 200 },
    { name: 'LinkedIn', st: 'warn', label: 'Blocked', note: 'blocked on page 2 · retry after 12:00', used: 38, limit: 150 },
  ];
  function side(aside) {
    for (const card of aside.querySelectorAll('.card.collect')) card.remove();
    aside.insertAdjacentHTML('beforeend', `<section class="card collect src-today" aria-labelledby="src-today-h">
        <div class="top"><h2 id="src-today-h">Sources today</h2><span class="unit">requests</span></div>
        <ul>${SOURCES.map((s) => `<li>${App.st(s.st, s.label)}<span class="name">${s.name}</span><span class="use" ${tip(`${s.used} of ${s.limit} requests today; the count starts again at midnight`)}>${s.used} / ${s.limit}</span>${s.note ? `<span class="src-note">${s.note}</span>` : ''}</li>`).join('')}</ul>
      </section>
      <section class="card collect stage-hint" aria-label="Schedule">
        <h2><button type="button" class="hint-toggle" aria-expanded="false" aria-controls="stage-hint-text">Next run tomorrow 06:00${CHEVRON}</button></h2>
        <p class="hint" id="stage-hint-text" hidden>Every day at 06:00. Starts on its own after a day without a run. <a href="settings.html#schedule">Change schedule</a></p>
      </section>`);
    const btn = aside.querySelector('.hint-toggle');
    btn.addEventListener('click', () => {
      const open = btn.getAttribute('aria-expanded') !== 'true';
      btn.setAttribute('aria-expanded', String(open));
      document.getElementById('stage-hint-text').hidden = !open;
    });
  }

  // ---------- Statuses of a raw vacancy, in the words of the glossary ----------
  const STATUS = {
    'With text': { name: 'Fully loaded', tone: 'ok', key: 'loaded' },
    'Waiting for text': { name: 'Not loaded yet', tone: 'violet', key: 'not-loaded' },
    'Dropped by title': { name: 'Filtered', tone: '', key: 'filtered', tip: 'Filtered by a title rule' },
    'Blocked company': { name: 'Blocked company', tone: 'warn', key: 'blocked' },
    Merged: { name: 'Merged', tone: 'merged', key: 'merged', tip: 'Merged with an earlier posting: part of that vacancy, not evaluated on its own' },
  };
  // The chip names the word the title rule found in the title; the rule's fail word is in its bubble.
  function foundWord(role, word) {
    const re = new RegExp(`\\b${word.replace('*', '\\w*')}\\b`, 'i');
    return role.match(re)?.[0] ?? word;
  }
  function statusCell(r) {
    const s = STATUS[r.status];
    const pill = s.tip ? `<span ${tip(s.tip, false)}>${App.pill(s.name, s.tone)}</span>` : App.pill(s.name, s.tone);
    if (r.word) return `${pill} <span class="chip m found" ${tip(`Fail word of the title rules: ${r.word}`, false)}>${foundWord(r.role, r.word)}</span>`;
    return r.status === 'Dropped by title' ? `${pill} <small class="muted">no pass word</small>` : pill;
  }
  // Under 600px the columns Place and Posted are left out; their words stand under the role.
  function whoCell(r, short) {
    const place = App.placeRow(r.place);
    const rest = short ? `, ${place}` : `<span class="narrow">, ${place} · ${r.posted}</span>`;
    return `<span class="who">${App.avatar(r.company)}<span><b data-tip="${esc(r.role)}" data-tip-cut>${r.role}</b><span>${r.company}${rest}</span></span></span>`;
  }
  function rawTable(rows, short) {
    const cols = [
      { h: 'Vacancy', cell: (r) => whoCell(r, short) },
      { h: 'Place', cls: 'wide', cell: (r) => App.placeRow(r.place) },
      { h: 'Source', cls: 'nowrap', cell: (r) => App.site(r.source) },
      { h: 'Posted', cls: 'muted nowrap wide', cell: (r) => r.posted },
      { h: 'Status', cls: 'status', cell: statusCell },
    ];
    return still(App.dt(short ? [cols[0], cols[4]] : cols, rows).replace('class="dt"', 'class="dt raw"'));
  }

  // ---------- Runs ----------
  // What the proposal says differently about each run of collect.html, by its place in RUNS. `note` is the one
  // sentence of the pane with the button named after the fix; `detail` goes into the bubble of its icon.
  // The runs before yesterday are those of 8 Dec: "today" is 10 Dec, its 06:00 run the last one.
  const RUN = {
    1: { sub: '11 new',
      sources: { swissdevjobs: { texts: 0, req: 1 }, LinkedIn: { fresh: 0, label: 'Blocked' } },
      note: { st: 'warn', label: 'Blocked', text: 'LinkedIn stopped: the site blocked the search (code 999).', to: 'Source settings', href: 'settings.html#sources' },
      fresh: [
        { role: 'Senior Backend Engineer, Ledger', company: 'Aarberg Fintech AG', place: 'bern', status: 'With text' },
        { role: 'Java Engineer, Route Planning', company: 'Sihltal Logistics AG', place: 'zurich', status: 'With text' },
        { role: 'Senior Backend Engineer (Java)', company: 'Glarus Data AG', place: 'cham', status: 'Waiting for text' },
      ] },
    3: { sub: 'jobs.ch ran 12 minutes earlier', took: '',
      note: { st: 'idle', label: 'Did not run', detail: 'asked sooner than the interval between runs', text: 'jobs.ch ran 12 minutes earlier: a source runs once an hour at most.' } },
    4: { note: { st: 'info', label: 'Worth knowing', text: 'jobs.ch reached the limit of 10 texts a run; the rest load with the next run.', to: 'Change limit', href: 'settings.html#sources' } },
    5: { note: { st: 'info', label: 'Worth knowing', text: 'A LinkedIn search returned more pages than the limit of 3.', to: 'Narrow search', href: 'settings.html#sources' } },
    6: { group: '8 Dec' },
    7: { day: '8 Dec', note: { st: 'fail', label: 'Failed', detail: 'page 1 was tried again after 5 s and 30 s', text: 'jobs.ch did not answer: the search timed out three times.', to: 'Collect again', again: true } },
    8: { day: '8 Dec', sub: '86 would be new', dry: true },
  };
  const PLACES = { zurich: 'Zürich', bern: 'Bern', cham: 'Cham' };
  const RUN_ST = { ok: 'Succeeded', warn: 'With a problem', fail: 'Failed', idle: 'Did not run' };
  const run = (r, i) => {
    const x = RUN[i] ?? {};
    if (r.group) return { ...r, ...x };
    return { ...r, ...x, sources: r.sources.map((s) => ({ ...s, ...(x.sources?.[s.name] ?? {}) })) };
  };
  // A zero is an empty cell.
  const n = (x) => x || '';
  // A header's bubble is reached by the keyboard on a wide screen; on a phone the header row is not shown.
  const head = (h, text) => `<span ${tip(text, !phone.matches)}>${h}</span>`;
  function sourceTable(r) {
    const sum = (k) => r.sources.reduce((a, s) => a + (s[k] ?? 0), 0);
    if (!sum('found') && !sum('req')) return '';
    const rows = r.sources.length > 1 ? [...r.sources, { total: true, found: sum('found'), fresh: sum('fresh'), title: sum('title'), merged: sum('merged'), texts: sum('texts'), req: sum('req') }] : r.sources;
    const html = App.dt([
      { h: 'Source', cell: (s) => s.total ? '<span class="total">Total</span>' : `<span class="cell-st">${App.st(s.st, s.label ?? RUN_ST[s.st])}<b>${s.name}</b></span>` },
      { h: 'Found', cls: 'num', cell: (s) => n(s.found) },
      { h: r.dry ? head('New', 'Would be new: a dry run saves nothing') : 'New', cls: 'num', cell: (s) => n(s.fresh) },
      { h: head('Filtered', 'Filtered by the title rules'), cls: 'num', cell: (s) => n(s.title) },
      { h: head('Merged', 'Merged with an earlier posting'), cls: 'num', cell: (s) => n(s.merged) },
      { h: head('Fully loaded', 'Vacancies whose text this run loaded'), cls: 'num', cell: (s) => n(s.texts) },
      { h: 'Requests', cls: 'num', cell: (s) => n(s.req) },
    ], rows).replace('class="dt"', 'class="dt by-source"');
    // Under 600px a source is a line of numbers with their words: the cell carries the word of its column.
    const names = ['', 'found', 'new', 'filtered', 'merged', 'fully loaded', 'requests'];
    const box = document.createElement('div');
    box.innerHTML = html;
    for (const tr of box.querySelectorAll('tbody tr')) [...tr.children].forEach((td, k) => { if (names[k]) td.dataset.h = names[k]; });
    return `<section aria-label="By source">${box.innerHTML}</section>`;
  }
  function note(x) {
    if (!x) return '';
    const action = x.again ? `<button type="button" class="btn" data-collect-again>${x.to}</button>` : x.to ? `<a class="btn" href="${x.href}">${x.to}</a>` : '';
    return `<ul class="attn run-note"><li>${App.st(x.st, x.detail ? `${x.label}: ${x.detail}` : x.label)}<span>${x.text}</span>${action}</li></ul>`;
  }
  function runPane(r) {
    const total = r.sources.reduce((a, s) => a + s.fresh, 0);
    const fresh = (r.fresh ?? []).map((v) => ({ ...v, place: { at: [{ name: PLACES[v.place] }] } }));
    return `<div class="screen-head"><div><h2>${r.day} ${r.at}</h2></div>${r.dry ? `<span ${tip(DRY)}>${App.pill('Dry run')}</span>` : ''}</div>
      ${note(r.note)}${sourceTable(r)}
      ${fresh.length ? `<section><h3>New vacancies<small>${fresh.length} of ${total}</small></h3>${rawTable(fresh, true)}<p class="note"><a href="#raw">All ${total}</a></p></section>` : ''}`;
  }
  function runs(sheet, RUNS) {
    const list = RUNS.map(run);
    sheet.className = 'sheet runs';
    sheet.innerHTML = `<div class="listcol"><div class="page-head"><div><h2 id="runs-h">Runs</h2></div></div>
        <form class="launch" aria-label="Collect now" onsubmit="return false"><select class="field" aria-label="Source"><option>All enabled sources</option><option>jobs.ch</option><option>swissdevjobs</option><option disabled>LinkedIn, after 12:00</option></select><label class="check" data-tip="${DRY}"><input type="checkbox" aria-description="${DRY}"> Dry run</label><button type="submit" class="btn primary">Collect now</button></form>
        <div class="panel" aria-labelledby="runs-h">${list.map((r, i) => r.group ? `${i ? '</ol></div>' : ''}<p class="daylabel">${r.group}</p><div class="table"><ol>`
          : `<li class="row" tabindex="-1" data-i="${i}"><div class="runrow">${still(App.st(r.st, RUN_ST[r.st]))}<span><b>${r.at}, ${r.by}</b><span class="sub">${r.sub}</span></span><span class="date">${r.took}</span></div></li>`).join('')}</ol></div></div>
        <div class="pager"><span>1–6 of 18</span><span class="grow"></span><button class="btn" type="button" disabled>Previous</button><button class="btn" type="button">Next</button></div>
      </div><aside class="pane" id="pane" aria-label="Selected run"></aside>`;
    const pane = document.getElementById('pane');
    const nav = rowList(sheet, (i) => { pane.innerHTML = runPane(list[i]); setQuery({ run: i }); });
    // "Collect again" is the play button of the strip.
    pane.addEventListener('click', (e) => { if (e.target.closest('[data-collect-again]')) document.querySelector('#strip [data-run="collect"]')?.click(); });
    const asked = Number(query().get('run'));
    nav.pick(list[asked] && !list[asked].group ? asked : 1);
  }

  // ---------- Raw vacancies ----------
  // The counts are those of Digest: 452 found, 128 not loaded yet, 145 filtered by title, 13 merged.
  const SEGS = [['', 'All', 452], ['not-loaded', 'Not loaded yet', 128], ['filtered', 'Filtered', 145], ['blocked', 'Blocked company', 7], ['merged', 'Merged', 13]];
  function raw(sheet, RAW) {
    const q = query();
    const f = { status: SEGS.some(([k]) => k === q.get('status')) ? q.get('status') : '', source: q.get('source') ?? '', q: q.get('q') ?? '' };
    sheet.className = 'sheet one';
    sheet.innerHTML = `<div class="screen-head"><div><h2>Raw vacancies</h2></div></div>
      <div class="toolbar">${App.seg(SEGS.map(([, name, count]) => [name, count]), 0).replace('class="seg"', 'class="seg wrap" aria-label="Status"')}
        <select class="field" id="raw-source" aria-label="Source"><option value="">All sources</option>${['jobs.ch', 'LinkedIn', 'swissdevjobs'].map((s) => `<option ${s === f.source ? 'selected' : ''}>${s}</option>`).join('')}</select>
        <span class="grow"></span>${App.search('Search role or company')}</div>
      <div id="raw-rows"></div>`;
    const segs = [...sheet.querySelectorAll('.seg button')], search = sheet.querySelector('.search input');
    search.value = f.q;
    const draw = () => {
      const word = f.q.trim().toLowerCase();
      const rows = RAW.filter((r) => (!f.status || STATUS[r.status].key === f.status) && (!f.source || r.source === f.source)
        && (!word || `${r.role} ${r.company}`.toLowerCase().includes(word)));
      segs.forEach((b, i) => b.setAttribute('aria-pressed', String(SEGS[i][0] === f.status)));
      const all = f.source || word ? rows.length : SEGS.find(([k]) => k === f.status)[2];
      document.getElementById('raw-rows').innerHTML = rows.length
        ? `${rawTable(rows)}<div class="pager"><span>1–${rows.length} of ${all}</span><span class="grow"></span><button class="btn" type="button" disabled>Previous</button><button class="btn" type="button" ${rows.length < all ? '' : 'disabled'}>Next</button></div>`
        : '<p class="note" role="status">No raw vacancy matches these filters.</p>';
      setQuery(f);
    };
    sheet.querySelector('.seg').addEventListener('click', (e) => { const b = e.target.closest('button'); if (b) { f.status = SEGS[segs.indexOf(b)][0]; draw(); } });
    sheet.querySelector('#raw-source').addEventListener('change', (e) => { f.source = e.target.value; draw(); });
    search.addEventListener('input', () => { f.q = search.value; draw(); });
    draw();
  }

  // ---------- Duplicates ----------
  // The verdicts in the words of the proposal: the system's "no duplicate" is "Different", your own decision stays
  // "Not a duplicate". `n` counts every decision kept (Digest: 13 merged); the list shows the newest of them.
  const VERDICTS = {
    merged: { name: 'Merged', tone: 'merged', n: 13 },
    doubtful: { name: 'Possible duplicate', tone: 'doubtful', n: 1 },
    parallel: { name: 'Parallel', tone: '', n: 2, tip: 'Two positions with one text: other cities, both still listed' },
    reposted: { name: 'Reposted', tone: '', n: 3, tip: 'Posted again after the earlier posting was taken down' },
    not_duplicate: { name: 'Not a duplicate', tone: '', n: 1, tip: 'Your decision: two vacancies' },
    split: { name: 'Split', tone: 'warn', n: 1, tip: 'You took a merged pair apart' },
    none: { name: 'Different', tone: '', n: 1, tip: 'Found different by the system' },
  };
  const SEGMENTS = ['', 'merged', 'doubtful'];
  const MORE = ['parallel', 'reposted', 'not_duplicate', 'split'];
  // The pair of today's run was merged by it; the rest keep the days of their decisions.
  const AT = { 0: 'today, 06:04' };
  const SHARE = (p) => `${p}% of its text is in the other posting`;
  // What a decision said, in the words of the proposal, by the pair's place in DUPS (and `none` for NONE).
  const NUMS = { 0: SHARE(95), 1: SHARE(74), 2: SHARE(96), 3: SHARE(99), 4: SHARE(68), 5: SHARE(93), 6: '88% similar', none: SHARE(41) };
  const LOG = {
    0: [[null, null, null, `${SHARE(95)} (90% merges). Same title, same place, other site.`]],
    1: [[null, null, null, `${SHARE(74)} (90% merges). Titles differ, same place, other site. Waits in Review → Possible duplicates.`]],
    2: [[null, null, null, `${SHARE(96)}, same title. Same region, other city, same site, both listed: two positions of one text.`]],
    4: [[null, null, null, 'Marked in Review → Possible duplicates.'], [null, null, null, `${SHARE(68)} (90% merges). Titles alike, same place, other site.`]],
    5: [[null, null, null, 'Taken apart on the Vacancy screen: two teams. The LinkedIn posting waits for evaluation again.'], [null, null, null, `${SHARE(93)} (90% merges). Same title, same place, other site.`]],
    6: [[null, null, null, 'Texts 88% similar, same title; the earlier posting was closed.']],
    none: [[null, null, null, `${SHARE(41)}: below 60%, so not even a possible duplicate. Titles differ.`]],
  };
  const POSTING = {
    'Waiting for the agent': ['Waits for evaluation'],
    'Dropped by title': ['Filtered', 'Filtered by a title rule'],
    'Merged into the jobs.ch posting': ['Merged', 'Merged into the jobs.ch posting'],
  };
  const when = (t) => t.replace(',', '');
  function dups(sheet, DUPS, NONE) {
    // Each pair once, in the words of the proposal.
    const lean = (d, key) => {
      const log = d.log.map(([at, who, what, expl], k) => [k === 0 && AT[key] ? AT[key] : at, who, what === 'no duplicate' ? 'different' : what, LOG[key]?.[k]?.[3] ?? expl]);
      return { ...d, at: AT[key] ?? d.at, nums: NUMS[key], log };
    };
    const ALL = DUPS.map((d, i) => lean(d, i));
    const DIFF = NONE.map((d) => lean(d, 'none'));
    const state = { none: query().get('state') === 'none', pair: Number(query().get('pair')) || 0, verdict: VERDICTS[query().get('verdict')] ? query().get('verdict') : '' };
    const vpill = (d, reach) => { const v = VERDICTS[d.verdict]; const p = App.pill(v.name, v.tone); return v.tip ? `<span class="vpill" ${tip(v.tip, reach)}>${p}</span>` : p; };
    const day = (d) => d.at.split(',')[0];
    // A row says the share in short; the whole sentence is in its pane and its bubble.
    const short = (t) => `<span class="share" data-tip="${esc(t)}">${t.match(/^\d+%/)[0]}</span>`;
    const row = (d, i) => {
      const a = App.placeRow(d.a.place), b = App.placeRow(d.b.place);
      return still(`<li class="row" tabindex="-1" data-i="${i}"><div class="duprow"><span class="sites">${App.site(d.a.site)}${App.site(d.b.site)}</span>
        <span class="title"><span class="first"><b data-tip="${esc(d.a.role)}" data-tip-cut>${d.a.role}</b>${vpill(d, false)}</span>${d.a.role === d.b.role ? '' : `<span class="and" data-tip="${esc(d.b.role)}" data-tip-cut>and ${d.b.role}</span>`}
        <span class="where">${d.a.company} · ${a}${a !== b ? ` and ${b}` : ''}</span><span class="nums">${short(d.nums)}<span class="date"> · ${d.by === 'you' ? 'you, ' : ''}${day(d)}</span></span></span></div></li>`);
    };
    const posting = (p, label) => {
      const [name, why] = POSTING[p.status[0]] ?? [p.status[0]];
      return `<div class="posting"><span class="head">${App.site(p.site)}${p.site}, ${p.date} · ${label}</span><b>${p.role}</b>
        <span class="where">${p.company} · ${App.placeRow(p.place)}</span>${why ? `<span ${tip(why)}>${App.pill(name, p.status[1])}</span>` : App.pill(name, p.status[1])}</div>`;
    };
    // Compare… first; no action is the violet one: the pair waits for no decision here.
    const actions = (d) => {
      const cmp = '<button class="btn" type="button" data-compare>Compare…</button>';
      if (d.verdict === 'merged') return `${cmp}<button class="btn" type="button">Split</button>`;
      if (d.verdict === 'not_duplicate' || d.verdict === 'split' || d.verdict === 'none') return `${cmp}<button class="btn" type="button">Merge</button>`;
      return `${cmp}<button class="btn" type="button">Merge</button><button class="btn" type="button">Not a duplicate</button>`;
    };
    // The heading is the pair's title; the verdict is its pill, who decided and when the log.
    const paneHtml = (d) => `<div class="screen-head"><div><h2>${d.a.role}</h2></div>${vpill(d, true)}</div>
      <div class="actions">${actions(d)}</div>
      <section><h3>Two postings</h3><div class="postings">${posting(d.a, 'earlier')}${posting(d.b, 'later')}</div></section>
      <section><h3>Decisions</h3><ol class="timeline">${d.log.map(([at, who, what, expl]) => `<li><time>${when(at)}</time><span class="who">${who === 'you' ? 'You' : 'System'}: ${what}.</span><span class="expl">${expl}</span></li>`).join('')}</ol></section>`;
    let list, current, nav;
    const count = (v) => v ? VERDICTS[v].n : MORE.concat(SEGMENTS.slice(1)).reduce((s, k) => s + VERDICTS[k].n, 0) + (state.none ? VERDICTS.none.n : 0);
    function draw() {
      const all = state.none ? [...ALL.slice(0, 3), ...DIFF, ...ALL.slice(3)] : ALL;
      list = all.filter((d) => !state.verdict || d.verdict === state.verdict);
      if (!list[state.pair]) state.pair = 0;
      const more = state.none ? [...MORE, 'none'] : MORE;
      if (!state.none && state.verdict === 'none') state.verdict = '';
      sheet.className = 'sheet dups';
      sheet.innerHTML = `<div class="listcol"><div class="page-head"><div><h2 id="dups-h">Duplicates</h2></div></div>
          <div class="toolbar">${App.seg(SEGMENTS.map((k) => [k ? VERDICTS[k].name : 'All', count(k)]), SEGMENTS.indexOf(state.verdict)).replace('class="seg"', 'class="seg wrap" aria-label="Verdict"')}
            <select class="field" data-more aria-label="Other verdicts"><option value="">Other verdicts</option>${more.map((k) => `<option value="${k}" ${k === state.verdict ? 'selected' : ''}>${VERDICTS[k].name} (${VERDICTS[k].n})</option>`).join('')}</select></div>
          <div class="toolbar"><label class="showall"><input type="checkbox" data-none ${state.none ? 'checked' : ''}> Show pairs found different (${VERDICTS.none.n})</label></div>
          ${list.length ? `<div class="panel" aria-labelledby="dups-h"><div class="table"><ol>${list.map(row).join('')}</ol></div></div>
          <div class="pager"><span>1–${list.length} of ${count(state.verdict)}</span><span class="grow"></span><button class="btn" type="button" disabled>Previous</button><button class="btn" type="button" ${list.length < count(state.verdict) ? '' : 'disabled'}>Next</button></div>` : ''}</div>
        <aside class="pane" id="pane" aria-label="Selected pair"></aside>`;
      for (const b of sheet.querySelectorAll('.seg button')) b.setAttribute('aria-pressed', String(SEGMENTS[[...b.parentElement.children].indexOf(b)] === state.verdict));
      const pane = document.getElementById('pane');
      nav = rowList(sheet, (i) => { state.pair = i; current = list[i]; pane.innerHTML = paneHtml(current); save(); });
      if (list.length) nav.pick(state.pair); else save();
    }
    const save = () => setQuery({ pair: state.pair || '', verdict: state.verdict, state: state.none ? 'none' : '' });
    const compare = () => App.compare.open({ verdict: current.verdict === 'none' ? 'not_duplicate' : current.verdict, signals: `${VERDICTS[current.verdict].name} by ${current.by === 'you' ? 'you' : 'the system'}, ${day(current)} · ${current.nums}`,
          a: current.a, b: current.b, chunks: [
            { side: 'a', t: `${current.a.company} · ${current.a.site} header` },
            { side: 'both', br: true, t: `${current.a.company} is looking for a ${current.a.role}. You design and build backend services with Java and Spring Boot together with the product team.` },
            { side: 'b', t: 'You also mentor two engineers and own the roadmap of the platform.' },
            { side: 'both', br: true, t: 'You bring five or more years of experience on the JVM and good English.' }] });
    const redraw = (focus) => { state.pair = 0; draw(); sheet.querySelector(focus)?.focus(); };
    dupView = {
      compare,
      showNone: (on) => { state.none = on; redraw('[data-none]'); },
      segment: (k) => { state.verdict = k; redraw(`.seg button:nth-child(${SEGMENTS.indexOf(k) + 1})`); },
      more: (k) => { state.verdict = k; redraw('[data-more]'); },
    };
    listenDups(sheet);
    draw();
  }
  // The listeners of the sheet outlive a redraw and a change of view: they speak to the view drawn last.
  let dupView = null;
  function listenDups(sheet) {
    if (sheet.dataset.dups) return;
    sheet.dataset.dups = 'on';
    sheet.addEventListener('click', (e) => {
      if (!sheet.classList.contains('dups')) return;
      const seg = e.target.closest('.seg button');
      if (seg) return dupView.segment(SEGMENTS[[...seg.parentElement.children].indexOf(seg)]);
      if (e.target.closest('[data-compare]')) dupView.compare();
    });
    sheet.addEventListener('change', (e) => {
      if (!sheet.classList.contains('dups')) return;
      if (e.target.matches('[data-none]')) dupView.showNone(e.target.checked);
      else if (e.target.matches('[data-more]')) dupView.more(e.target.value);
    });
  }

  return { side, rawTable, runs, raw, dups };
})();
