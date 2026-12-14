// Shared parts of the mockups: the shell (rail and pipeline strip) and small widget builders.
// Invented data only. In the app the strip is fed by GET /api/pipeline.
const App = (() => {
  // 48 x 48 drawings. Class "f" takes the second tone (the Collect spider is solid like the logo mark); "reel", "thread" and "fall" move while the stage runs.
  const PICS = {
    collect: `
      <g class="spider" transform="translate(0 -3.375) scale(1.5)">
        <path class="thread" d="M16 2.25 V11"/>
        <path class="thread src" d="M21.5 29 Q22.5 30.5 24 30.25"/>
        <path d="M12.5 17.5 L8 16 L5 12.5 M12.5 20 L8 21 L5.5 25 M13.5 22 L11 25.5 L10.5 29"/>
        <path d="M19.5 17.5 L24 16 L27 12.5 M19.5 20 L24 21 L26.5 25 M18.5 22 L21 25.5 L21.5 29"/>
        <path class="reel-l" d="M13 15.5 L9.5 12 L8 7.5"/>
        <path class="reel-r" d="M19 15.5 L22.5 12 L24 7.5"/>
        <ellipse class="body" cx="16" cy="19.8" rx="3.9" ry="4.9"/>
        <circle class="body" cx="16" cy="13.2" r="2.6"/>
      </g>
      <g class="src"><rect x="36" y="36" width="12" height="12" rx="3"/><text x="42" y="45.2">L</text></g>`,
    evaluate: `
      <circle class="dot fall" cx="17" cy="7" r="1.8"/><circle class="dot fall" cx="25" cy="5" r="1.8"/><circle class="dot fall" cx="32" cy="8" r="1.8"/>
      <path class="f" d="M8 15 H40 L28 29 V40 L20 43 V29 Z"/>`,
    review: `
      <path class="f" d="M6 28 L12 10 H36 L42 28 V38 A2 2 0 0 1 40 40 H8 A2 2 0 0 1 6 38 Z"/>
      <path d="M6 28 H16 L18 33 H30 L32 28 H42 M17 16 H31 M15 21.5 H33"/>`,
    prepare: `
      <path class="f" d="M10 5 H26 L34 13 V43 H10 Z"/>
      <path d="M26 5 V13 H34 M15 21 H29 M15 27 H27 M15 33 H22"/>
      <path class="f" d="M28 44 L30 36.5 L40.5 26 L45 30.5 L34.5 41 Z"/>`,
    applied: `
      <path class="f" d="M44 6 L4 22 L19 28 L25 43 Z"/>
      <path d="M44 6 L19 28"/><path d="M5 36 L11 33 M9 43 L14 39"/>`,
  };
  // A hint: the one bubble of the screen (`data-tip`), never the browser's tooltip.
  // `reach` makes a plain element focusable, so the keyboard opens its bubble too.
  const hint = (text, reach = false) => `data-tip="${text}"${reach ? ' tabindex="0"' : ''}`;
  const pic = (key) => `<svg class="pic" viewBox="0 0 48 48" aria-hidden="true">${PICS[key]}</svg>`;

  // you: waiting for the user; ai: waiting for the agent (null when the agent has no part in the stage)
  // Nothing under a tile. `tip` is what the bubble of the tile says after the name and the state of a
  // built-in run, in the words of the glossary and without zero parts; the same details are on the stage's screen.
  const PIPE = [
    { key: 'collect', name: 'Collect', you: 0, ai: null, run: true, warn: true, cls: 'warned', state: 'LinkedIn blocked the search',
      tip: ['128 not loaded yet', 'last collected today 06:00', '145 filtered by title, 13 merged with an earlier posting'] },
    { key: 'evaluate', name: 'Evaluate', you: 0, ai: 2, run: true,
      tip: ['2 wait for evaluation', '2 skipped by the built-in evaluation', '149 filtered by hard rules'] },
    { key: 'review', name: 'Review', you: 5, ai: null, tip: ['5 new: green 2, yellow 3', '6 rejected by you'] },
    { key: 'prepare', name: 'Prepare', you: 2, ai: null, tip: ['2 to apply'] },
    { key: 'applied', name: 'Applied', you: 0, ai: null, tip: ['8 applied, 2 of them from the pipeline'] },
  ];
  const AS_DRAWN = PIPE.map((s) => ({ ...s }));
  const EVAL_TIP = 'Start the built-in evaluation';

  const PLAY = '<svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 1 L11 6 L2 11 Z"/></svg>';
  const STOP = '<svg viewBox="0 0 12 12" aria-hidden="true"><rect x="2" y="2" width="8" height="8" rx="1"/></svg>';

  // The built-in evaluation: the server calls the model with the user's key (GET /api/pipeline, `builtIn` of Evaluate).
  // Every page with the strip or the large flow takes its state from `?eval=`: idle (default), nokey, empty, price,
  // running, stopping, done, limit, key-error, billing, model (no model the server knows is available to the key),
  // overloaded, conflict (a press answers 409).
  const EVAL_STATES = ['idle', 'nokey', 'empty', 'price', 'running', 'stopping', 'done', 'limit', 'key-error', 'billing', 'model', 'overloaded', 'conflict'];
  const qEval = new URLSearchParams(location.search).get('eval');
  let evalState = EVAL_STATES.includes(qEval) ? qEval : 'idle';
  let evalDone = 24, evalCost = 0.31;
  const usd = (x) => '$' + x.toFixed(2);
  // What the play button of Evaluate is, says and does in each state; `warn` is the soft amber "!" of a failed run.
  function evalRun() {
    const progress = `evaluated ${evalDone} · ${usd(evalCost)} of $2.00`;
    return {
      idle: { act: 'start', tip: EVAL_TIP, state: '' },
      done: { act: 'start', tip: EVAL_TIP, state: 'built-in run done 09:18: 17 evaluated · $0.38' },
      limit: { act: 'start', tip: EVAL_TIP, state: 'built-in run stopped at its limit: $2.00' },
      nokey: { act: 'settings', tip: 'Set an API key in Settings → AI to evaluate here', state: '' },
      empty: { act: 'off', tip: 'Nothing to evaluate: the queues are empty', state: '' },
      price: { act: 'off', tip: 'The price of claude-sonnet-5-7, chosen under Manual, is unknown: choose another model or a tier, or set the money limit to 0 in Settings → AI', state: '' },
      running: { act: 'stop', tip: `Stop the evaluation: ${progress}`, state: progress, running: true },
      stopping: { act: 'stopping', tip: `Stopping… ${progress}`, state: `stopping… ${progress}`, running: true },
      'key-error': { act: 'start', tip: EVAL_TIP, state: 'Anthropic did not accept the key', warn: true },
      billing: { act: 'start', tip: EVAL_TIP, state: 'Anthropic refused because of billing', warn: true },
      model: { act: 'start', tip: EVAL_TIP, state: 'no model available to the key', warn: true },
      overloaded: { act: 'start', tip: EVAL_TIP, state: 'Anthropic is not available now', warn: true },
      conflict: { act: 'start', tip: EVAL_TIP, state: '' },
    }[evalState];
  }
  // A failed run in the words of its line in Needs attention.
  const EVAL_FAILED = {
    'key-error': 'evaluation stopped: Anthropic rejected the API key',
    billing: 'evaluation stopped: Anthropic refused because of billing',
    model: 'evaluation stopped: no known model is available to the API key',
    overloaded: 'evaluation stopped: Anthropic is overloaded',
  };
  // The round button on a stage: Collect always plays; Evaluate plays, stops or stays grey.
  function runButton(s) {
    if (!s.run) return '';
    if (s.key === 'collect') return `<button class="run" type="button" data-run="collect" ${s.cls === 'running' ? 'disabled' : ''} ${hint('Collect now')} aria-label="Collect now">${PLAY}</button>`;
    const r = evalRun();
    if (r.act === 'stop') return `<button class="run stop" type="button" data-run="stop" ${hint(r.tip)} aria-label="${r.tip}">${STOP}</button>`;
    if (r.act === 'stopping') return `<button class="run stop" type="button" disabled ${hint(r.tip)} aria-label="${r.tip}">${STOP}</button>`;
    if (r.act === 'off') return `<button class="run" type="button" disabled ${hint(r.tip)} aria-label="${r.tip}">${PLAY}</button>`;
    if (r.act === 'settings') return `<a class="run off" href="settings.html#ai" ${hint(r.tip)} aria-label="${r.tip}">${PLAY}</a>`;
    return `<button class="run" type="button" data-run="evaluate" ${hint(r.tip)} aria-label="${r.tip}">${PLAY}</button>`;
  }
  // The stage as the strip and the flow draw it, with the built-in run folded into Evaluate.
  function stageNow(s) {
    if (s.key !== 'evaluate') return s;
    const r = evalRun();
    return { ...s, warn: !!r.warn, cls: [r.warn ? 'warned' : '', r.running ? 'running' : ''].join(' '), state: EVAL_FAILED[evalState] || r.state || s.state };
  }
  // What the bubble of a stage says: the name once, the state of the run, then the details.
  const tipOf = (s) => [s.name, [s.state, ...s.tip].filter(Boolean).join('; ')].filter(Boolean).join(': ');

  function flow(current) {
    const arrow = '<li class="arrow" aria-hidden="true"><i></i><i></i><i></i></li>';
    return PIPE.map(stageNow).map((s) => {
      const tip = tipOf(s);
      const marks = [
        s.warn ? '<span class="bdg warn">!</span>' : s.you > 0 ? `<span class="bdg you">${s.you}</span>` : '',
        s.ai === null ? '' : `<span class="bdg ai ${s.ai > 0 ? 'has' : ''}">AI${s.ai > 0 ? `<b>${s.ai}</b>` : ''}</span>`,
        runButton(s),
      ].join('');
      return `<li class="stage ${s.cls || ''}" data-stage="${s.key}" ${s.key === current ? 'aria-current="page"' : ''}>
          <span class="tilewrap"><a class="tile" href="${s.key}.html" ${hint(tip)} aria-label="${tip}">${pic(s.key)}</a>${marks}</span>
          <span class="name">${s.name}</span></li>`;
    }).join(arrow);
  }

  // The strip on top of the stage screens: a line of tabs with marks.
  function strip(current) {
    // A count over 99 reads 99+ in the strip; the bubble has the number.
    const n = (x) => x > 99 ? '99+' : x;
    return PIPE.map(stageNow).map((s) => {
      const tip = tipOf(s);
      // One bubble for a stage, on its link: the marks carry none of their own.
      const marks = (s.ai === null ? '' : `<span class="cnt ai ${s.ai > 0 ? '' : 'none'}">AI${s.ai > 0 ? ' ' + n(s.ai) : ''}</span>`) +
        (s.warn ? '<span class="cnt warn">!</span>' : '') + (s.you > 0 ? `<span class="cnt you">${n(s.you)}</span>` : '');
      return `<li class="stage ${s.cls || ''}" data-stage="${s.key}" ${s.key === current ? 'aria-current="page"' : ''}>
        <a href="${s.key}.html" data-tip="${tip}" aria-label="${tip}">${pic(s.key)}<span class="word">${s.name}</span>${marks}</a>
        ${runButton(s)}</li>`;
    }).join('<li class="sep" aria-hidden="true"><i></i></li>');
  }

  const RAIL = [
    ['digest', 'Digest', 'digest.html', '<rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/>'],
    ['companies', 'Companies', '#', '<path d="M3 21h18M5 21V7l7-4 7 4v14M9 9h1M14 9h1M9 13h1M14 13h1M9 17h1M14 17h1"/>'],
    null,
    // `n`: what waits for the user in Settings (places to mark, proposals to answer); the rail shows it as a count.
    ['settings', 'Settings', 'settings.html', '<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>', 6, '6 wait for you: 4 places, 2 proposals'],
  ];

  // Fills #rail and #strip. `current` is a stage key or a rail key.
  function shell(current) {
    document.getElementById('rail').innerHTML = '<a class="logo" href="digest.html" aria-label="Jobs crawler, home"><svg class="mark" viewBox="0 0 32 32" aria-hidden="true"><path d="M16 0V11" stroke-width="1.4" stroke-linecap="butt"/><path d="M13 15.5L9.5 12L8 7.5M12.5 17.5L8 16L5 12.5M12.5 20L8 21L5.5 25M13.5 22L11 25.5L10.5 29M19 15.5L22.5 12L24 7.5M19.5 17.5L24 16L27 12.5M19.5 20L24 21L26.5 25M18.5 22L21 25.5L21.5 29" stroke-width="1.9"/><circle cx="16" cy="13.2" r="2.6"/><ellipse cx="16" cy="19.8" rx="3.9" ry="4.9"/></svg></a>' + RAIL.map((r) => r === null ? '<span class="spacer"></span>'
      : `<a href="${r[2]}" ${r[0] === current ? 'aria-current="page"' : ''} ${hint(`${r[1]}${r[4] ? ': ' + r[5] : ''}`)}><svg class="i" viewBox="0 0 24 24">${r[3]}</svg><span class="sr-only">${r[1]}${r[4] ? ', ' + r[5] : ''}</span>${r[4] ? `<span class="rail-n" aria-hidden="true">${r[4]}</span>` : ''}</a>`).join('');
    const top = document.getElementById('strip');
    if (top) top.innerHTML = strip(current);
    shellCurrent = current;
    document.addEventListener('click', (e) => {
      const b = e.target.closest('button.run');
      if (!b || b.disabled) return;
      if (b.dataset.run === 'collect') return collectNow();
      if (b.dataset.run === 'evaluate') return askEvaluate();
      if (b.dataset.run === 'stop') return stopEvaluate();
    });
  }
  let shellCurrent = '';
  // "Collect now": in the mockup the stage runs for a few seconds.
  function collectNow() {
    const stages = document.querySelectorAll('.stage[data-stage="collect"]');
    for (const s of stages) { s.classList.add('running'); s.querySelector('.run').disabled = true; }
    setTimeout(() => { for (const s of stages) { s.classList.remove('running'); s.querySelector('.run').disabled = false; } }, 6000);
  }

  // Redraws what shows the built-in run: the strip, the large flow (#flow) and whoever listens to `evalchange`.
  function evalChanged(state) {
    evalState = state;
    const top = document.getElementById('strip');
    if (top) top.innerHTML = strip(shellCurrent);
    const big = document.getElementById('flow');
    if (big) big.innerHTML = flow(shellCurrent);
    document.dispatchEvent(new CustomEvent('evalchange', { detail: state }));
  }
  // A demo state of pipeline.html: the state of the built-in run and, by stage key, what differs from the stages of
  // Digest.
  function demo(run, stages = {}) {
    clearInterval(evalTimer);
    PIPE.forEach((s, i) => Object.assign(s, { warn: false, cls: '', state: '' }, AS_DRAWN[i], stages[s.key]));
    evalChanged(run);
  }
  // The question before a built-in run (app-confirm), with the limits and the provider from Settings → AI.
  let askDlg;
  function askEvaluate() {
    if (!askDlg) {
      askDlg = document.createElement('dialog');
      askDlg.className = 'ask'; askDlg.setAttribute('role', 'alertdialog'); askDlg.setAttribute('aria-labelledby', 'ask-eval-h');
      document.body.append(askDlg);
      askDlg.addEventListener('click', (e) => {
        const b = e.target.closest('button');
        if (!b) return;
        askDlg.close();
        if ('go' in b.dataset) startEvaluate();
      });
    }
    askDlg.innerHTML = `<h2 id="ask-eval-h">Evaluate with Claude?</h2>
      <p>Evaluate up to 100 vacancies a step with Claude (Anthropic), for no more than $2.00? The texts of the vacancies and your criteria go to Anthropic.</p>
      <p class="fine">2 vacancies wait for evaluation. Limits and models are in <a href="settings.html#ai">Settings → AI</a>.</p>
      <div class="foot"><button type="button" class="btn" data-no>Cancel</button><button type="button" class="btn primary" data-go>Evaluate</button></div>`;
    askDlg.showModal();
    askDlg.querySelector('[data-no]').focus();
  }
  // In the mockup a run evaluates a vacancy a second; Stop ends it after the call under way.
  let evalTimer;
  function startEvaluate() {
    if (evalState === 'conflict') return toast('Evaluation is already running: it was started from another tab.');
    evalDone = 0; evalCost = 0;
    evalChanged('running');
    clearInterval(evalTimer);
    evalTimer = setInterval(() => {
      evalDone += 1; evalCost += 0.017;
      if (evalDone >= 17) { clearInterval(evalTimer); return evalChanged('done'); }
      evalChanged(evalState);
    }, 1000);
  }
  function stopEvaluate() {
    clearInterval(evalTimer);
    evalChanged('stopping');
    setTimeout(() => evalChanged('idle'), 2500);
  }
  function toast(text) {
    const t = document.createElement('div');
    t.className = 'toast'; t.setAttribute('role', 'status'); t.textContent = text;
    document.body.append(t);
    setTimeout(() => t.remove(), 4000);
  }
  // The attention line of Digest while the last built-in run failed: one sentence (what stopped and why) and one
  // action named after the fix; `run` asks to evaluate again.
  function evalAttention() {
    const fix = { st: 'fail', label: 'Failed', href: 'settings.html#ai' };
    if (evalState === 'key-error') return { ...fix, text: 'Evaluation stopped: Anthropic rejected the API key.', to: 'Replace key' };
    if (evalState === 'billing') return { ...fix, text: 'Evaluation stopped: Anthropic refused because of billing.', to: 'Check billing' };
    if (evalState === 'model') return { ...fix, text: 'Evaluation stopped: no known model is available to the API key.', to: 'Choose model' };
    if (evalState === 'overloaded') return { st: 'fail', label: 'Failed', text: 'Evaluation stopped: Anthropic is overloaded.', to: 'Try again', run: true };
    return null;
  }

  // ---------- Small widgets ----------
  const initials = (name) => name.replace(/\b(AG|SA|GmbH|Ltd|Inc)\b/g, '').trim().split(/\s+/).slice(0, 2).map((w) => w[0]).join('').toUpperCase();
  function avatar(company) {
    return `<span class="avatar" aria-hidden="true">${initials(company)}</span>`;
  }
  const who = (role, company, city) => `<span class="who">${avatar(company)}<span><b>${role}</b><span>${company}${city ? ', ' + city : ''}</span></span></span>`;
  const pill = (text, tone = '') => `<span class="pill ${tone}">${text}</span>`;

  const ST = {
    ok: ['Succeeded', '<path d="M2.6 6.4 5 8.8l4.4-5"/>'],
    fail: ['Failed', '<path d="M3.5 3.5l5 5M8.5 3.5l-5 5"/>'],
    warn: ['Finished with a problem', '<path d="M6 3v3.6M6 8.7v.1"/>'],
    run: ['Running', '<path d="M6 3.2V6l1.9 1.2"/>'],
    idle: ['Did not run', '<path d="M3.5 6h5"/>'],
    info: ['Worth knowing', '<path d="M6 5.4v3.4M6 3.3v.1"/>'],
  };
  const st = (kind, title) => `<span class="st ${kind}" ${hint(title ?? ST[kind][0], true)}><svg viewBox="0 0 12 12" aria-hidden="true">${ST[kind][1]}</svg><span class="sr-only">${title ?? ST[kind][0]}</span></span>`;

  // cols: [{ h, cls, cell: (row) => html }]; a row { group: 'Today' } becomes a group line.
  function dt(cols, rows) {
    return `<div class="dt-wrap"><table class="dt"><thead><tr>${cols.map((c) => `<th class="${c.cls ?? ''}">${c.h}</th>`).join('')}</tr></thead><tbody>` +
      rows.map((r, i) => r.group ? `<tr class="group"><td colspan="${cols.length}">${r.group}</td></tr>`
        : `<tr data-row="${i}">${cols.map((c) => `<td class="${c.cls ?? ''}">${c.cell(r)}</td>`).join('')}</tr>`).join('') + '</tbody></table></div>';
  }
  // The two numbers stand under the heading of the column; no bubble repeats them.
  const use = (used, limit) => `<span class="use ${used >= limit ? 'full' : ''}"><span class="track"><span class="fill" style="width:${Math.min(100, 100 * used / limit)}%"></span></span>${used} / ${limit}</span>`;
  const seg = (items, active) => `<div class="seg" role="group">${items.map(([label, n], i) => `<button type="button" aria-pressed="${i === active}">${label}${n === undefined ? '' : `<b>${n}</b>`}</button>`).join('')}</div>`;
  // rows: [label, value, quiet?]; bars share one scale from zero.
  function bars(rows) {
    const max = Math.max(...rows.map((r) => r[1]));
    return `<div class="bars">${rows.map(([label, v, quiet]) => `<span class="lab" data-tip="${label}" data-tip-cut>${label}</span><span class="track"><span class="fill ${quiet ? 'quiet' : ''}" style="width:${100 * v / max}%"></span></span><span class="val">${v}</span>`).join('')}</div>`;
  }
  const kv = (pairs) => `<dl class="kv">${pairs.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>`;
  const steps = (names, at) => '<ol class="steps">' + names.map((n, i) => `<li class="${i < at ? 'done' : i === at ? 'now' : ''}"><span class="dot">${i < at ? '<svg class="i" viewBox="0 0 24 24"><path d="M20 6 9 17l-5-5"/></svg>' : ''}</span>${n}</li>`).join('') + '</ol>';
  const SEARCH = '<svg class="i" viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>';
  const search = (placeholder) => `<label class="search">${SEARCH}<input type="search" placeholder="${placeholder}" aria-label="${placeholder}"></label>`;

  // Files of an application: full paths on the user's computer. The app only stores the strings; a click copies one.
  const files = (list) => `<ul class="files">${list.map(([kind, path]) => `<li><span class="kind">${kind[0].toUpperCase() + kind.slice(1)}</span><button type="button" class="mono path" data-copy="${path}" ${hint('Copy the path')}>${path}</button></li>`).join('')}</ul>`;
  document.addEventListener('click', (e) => {
    const b = e.target.closest('[data-copy]');
    if (!b) return;
    navigator.clipboard?.writeText(b.dataset.copy).catch(() => {});
    b.classList.add('copied');
    setTimeout(() => b.classList.remove('copied'), 1200);
  });

  // Side navigation of a screen: items { id, name, n, sub } switch views by the hash.
  function sideNav(el, items, onSelect) {
    el.innerHTML = '<div class="nav">' + items.map((it) => it.label ? `</div><p class="label">${it.label}</p><div class="nav">`
      : `<button class="tab plain ${it.sub ? 'sub-item' : ''}" type="button" data-view="${it.id}"><span class="name">${it.name}</span><span class="n ${it.n ? '' : 'zero'}">${it.n || ''}</span></button>`).join('') + '</div>';
    const select = (id) => {
      const it = items.find((x) => x.id === id) ?? items[0];
      for (const b of el.querySelectorAll('.tab')) b.setAttribute('aria-selected', String(b.dataset.view === it.id));
      history.replaceState(null, '', '#' + it.id);
      onSelect(it);
    };
    el.addEventListener('click', (e) => { const b = e.target.closest('.tab'); if (b) select(b.dataset.view); });
    select(location.hash.slice(1));
    return select;
  }


  // ---------- Places and duplicates ----------
  // Sites: the letter and the colour are declared by the source adapter.
  const SITES = { 'jobs.ch': ['J', '#1f4fd1'], LinkedIn: ['L', '#0a66c2'], swissdevjobs: ['S', '#0f766e'] };
  const site = (name) => `<span class="site" style="--site:${SITES[name][1]}" ${hint(name)}>${SITES[name][0]}<span class="sr-only"> ${name}</span></span>`;

  // A place of a vacancy: { at: [{ name, region, country }], raw } once its spelling is marked, { raw } while it is not.
  // Shown by the name of the lowest place found, nothing above it: `Zürich`, several places
  // `Bern, Luzern +1`. The path, code and spellings are in Settings → Places. A spelling not marked yet stays as the
  // site wrote it, in grey and italic with a dotted line, so it is not told by colour alone.
  const UNREC = 'Place not recognised yet';
  function placeRow(p) {
    if (p.remote) return 'Remote';
    if (!p.at) return `<span class="unrec" ${hint(UNREC, true)}>${p.raw}</span>`;
    if (p.at.length === 1) return p.at[0].name;
    const more = p.at.length - 2;
    return `<span ${hint(p.at.map((x) => x.name).join(', '), true)}>${p.at[0].name}, ${p.at[1].name}${more > 0 ? ` +${more}` : ''}</span>`;
  }
  // The fact of a vacancy: each place a link to Settings → Places with that place open.
  const placeId = (name) => name.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  function placeFact(p) {
    if (!p.at) return `<span class="unrec" ${hint(UNREC, true)}>${p.raw}</span> <span class="tag-unrec">unrecognized</span>`;
    return p.at.map((x) => `<a href="settings.html?place=${placeId(x.name)}#places" ${hint(`${x.name} in Settings → Places`)}>${x.name}</a>`).join(', ');
  }

  // "N similar ▾": the group of a vacancy, one shared menu (shared/related-menu). A page sets the handlers:
  // group(button) returns { current, items }, pick(item) opens a vacancy, compare(item) opens the pair.
  const KIND = { primary: 'main vacancy', merged: 'merged', parallel: 'parallel', repost: 'repost', doubtful: 'possible duplicate' };
  const relatedButton = (n) => `<button type="button" class="btn rel-btn" data-related aria-haspopup="menu" aria-expanded="false">${n} similar <span aria-hidden="true">▾</span> <kbd>r</kbd></button>`;
  const related = (() => {
    let menu, btn, data, handlers = {};
    const items = () => [...menu.querySelectorAll('[role=menuitem]')];
    function itemHtml(it, i) {
      const line = `<span class="rel-line"><b>${placeRow(it.place)}</b><span>${it.date}</span>${it.kind && it.kind !== 'merged' && it.kind !== 'primary' ? `<span class="kind ${it.kind}">${KIND[it.kind]}</span>` : ''}</span>
        <span class="rel-role">${it.role}</span>${it.why ? `<span class="why">${it.why}</span>` : ''}`;
      if (it.self) return `<div class="rel-item is-this">${site(it.site)}<span class="rel-main">${line}</span><span class="rel-st"><span class="this">this</span>${it.status}</span></div>`;
      return `<button type="button" role="menuitem" class="rel-item" data-i="${i}" tabindex="-1">${site(it.site)}<span class="rel-main">${line}</span><span class="rel-st">${it.status}</span></button>`;
    }
    function render() {
      const sec = (title, list) => list.length ? `<p class="rel-sec">${title}</p>${list.map(([it, i]) => itemHtml(it, i)).join('')}` : '';
      const all = data.items.map((it, i) => [it, i]);
      menu.innerHTML = `${itemHtml(data.current, -1)}${sec('Merged into', all.filter(([it]) => it.kind === 'primary'))}${sec('Merged into this', all.filter(([it]) => it.kind === 'merged'))}${sec('Similar', all.filter(([it]) => it.kind !== 'merged' && it.kind !== 'primary'))}
        <div class="rel-foot"><span></span><button type="button" class="btn" data-rel-compare>Compare…</button></div>`;
    }
    function ensure() {
      if (menu) return;
      menu = document.createElement('div');
      menu.className = 'rel-menu'; menu.setAttribute('role', 'menu'); menu.setAttribute('aria-label', 'Similar postings'); menu.popover = 'auto';
      document.body.append(menu);
      menu.addEventListener('toggle', (e) => {
        btn?.setAttribute('aria-expanded', String(e.newState === 'open'));
        if (e.newState === 'closed' && (document.activeElement === document.body || menu.contains(document.activeElement))) btn?.focus();
      });
      menu.addEventListener('keydown', (e) => {
        const list = items(), at = list.indexOf(document.activeElement);
        if (e.key === 'j' || e.key === 'ArrowDown') list[(at + 1) % list.length].focus();
        else if (e.key === 'k' || e.key === 'ArrowUp') list[(at - 1 + list.length) % list.length].focus();
        else if (e.key === 'Enter' && at >= 0) pick(list[at]);
        else return;
        e.preventDefault(); e.stopPropagation();
      });
      menu.addEventListener('click', (e) => {
        const b = e.target.closest('[role=menuitem]');
        if (b) return pick(b);
        if (e.target.closest('[data-rel-compare]')) {
          const focused = items().find((x) => x.classList.contains('is-focus')) ?? items()[0];
          menu.hidePopover();
          handlers.compare?.(data.items[focused.dataset.i]);
        }
      });
      // Compare… compares with the item that had the focus last.
      menu.addEventListener('focusin', (e) => { if (e.target.matches('[role=menuitem]')) for (const x of items()) x.classList.toggle('is-focus', x === e.target); });
    }
    function pick(b) { menu.hidePopover(); handlers.pick?.(data.items[b.dataset.i]); }
    function open(button) {
      ensure();
      btn = button; data = handlers.group(button);
      render();
      menu.showPopover();
      const r = btn.getBoundingClientRect();
      menu.style.top = `${Math.min(r.bottom + 4, innerHeight - menu.offsetHeight - 8)}px`;
      menu.style.left = `${Math.max(8, Math.min(r.left, innerWidth - menu.offsetWidth - 8))}px`;
      items()[0]?.focus();
    }
    document.addEventListener('click', (e) => { const b = e.target.closest('[data-related]'); if (b && handlers.group) { e.stopPropagation(); open(b); } }, true);
    return { set: (h) => { handlers = h; }, open, isOpen: () => !!menu && menu.matches(':popover-open') };
  })();

  // Compare: two postings side by side (app-duplicate-pair, full width over the screen). The server cuts both texts
  // into parts with the same normalisation it compares with: `both` is in both texts and stays quiet, `a` or `b` is
  // only in that one and is marked, `skip` is a line our adapter adds and that is not compared.
  // Under 900px the two texts do not fit side by side: tabs show one text at a time.
  // The open pair is in the query (`compare=<otherId>` in the app), so Back in the browser closes it.
  const compare = (() => {
    let dlg, pair, tab = 'a';
    const side = (k) => {
      const s = pair[k];
      return `<div class="cmp-side" data-side="${k}">${site(s.site)}<div><b class="cmp-role">${s.role}</b><span class="cmp-where">${s.company} · ${placeRow(s.place)} · ${s.site}, ${s.date}</span><span class="cmp-st">${pill(s.status[0], s.status[1])}</span></div></div>`;
    };
    const part = (c, k) => c.side === 'both' ? `<span class="both">${c.t}</span>` : c.side === 'skip' ? `<span class="skip" ${hint('Added by our adapter; not compared', true)}>${c.t}</span>`
      : `<span class="own own-${k}"${k === 'one' ? ` data-from="${pair[c.side].site}"` : ''}>${c.t}</span>`;
    const text = (k) => pair.chunks.filter((c) => c.side === 'both' || c.side === k || (c.side === 'skip' && c.of === k))
      .map((c, i) => (c.br && i ? '<br><br>' : '') + part(c, k)).join(' ');
    function actions() {
      if (pair.verdict === 'merged') return `<button type="button" class="btn" data-cmp="split">Split</button><span class="cmp-note">Two vacancies again; the merged one waits for evaluation.</span>`;
      return '<button type="button" class="btn primary" data-cmp="merge">Merge</button><button type="button" class="btn" data-cmp="notdup">Not a duplicate</button><span class="cmp-note">Split undoes a merge.</span>';
    }
    function render() {
      dlg.innerHTML = `<div class="cmp-head"><div><h2>Compare</h2><p class="cmp-sig">${pair.signals}</p></div>
          <button type="button" class="btn" data-cmp="close" aria-label="Close">Close <kbd>Esc</kbd></button></div>
        <div class="cmp-actions">${actions()}</div>
        <div class="cmp-legend"><span><span class="own">marked</span> only here</span><span><span class="both">grey</span> in both</span><span><span class="skip">struck</span> not compared</span></div>
        <div class="cmp-tabs" role="tablist" aria-label="Posting">${['a', 'b'].map((k) => `<button type="button" role="tab" aria-selected="${tab === k}" data-cmptab="${k}">${site(pair[k].site)} ${pair[k].site}, ${pair[k].date}</button>`).join('')}</div>
        <div class="cmp-body" data-show="${tab}">
          <div class="cmp-col" data-col="a">${side('a')}<div class="cmp-text">${text('a')}</div></div>
          <div class="cmp-col" data-col="b">${side('b')}<div class="cmp-text">${text('b')}</div></div>
        </div>`;
    }
    function ensure() {
      if (dlg) return;
      dlg = document.createElement('dialog');
      dlg.className = 'cmp'; dlg.setAttribute('aria-label', 'Compare two postings');
      document.body.append(dlg);
      dlg.addEventListener('click', (e) => {
        const b = e.target.closest('button');
        if (b?.dataset.cmptab) { tab = b.dataset.cmptab; render(); dlg.querySelector(`[data-cmptab="${tab}"]`).focus(); return; }
        if (b?.dataset.cmp === 'close') return dlg.close();
        if (b?.dataset.cmp) {
          const done = { merge: 'Merged. Split undoes it.', notdup: 'Kept as two vacancies.', split: `Split. The merged one waits for evaluation.` }[b.dataset.cmp];
          dlg.querySelector('.cmp-actions').innerHTML = `<p class="cmp-done" role="status">${done}</p>`;
        }
      });
      // Back closes the pair; closing it (Close, Esc) goes back, so the address loses `compare` again.
      dlg.addEventListener('close', () => { if (history.state?.compare) history.back(); });
      addEventListener('popstate', () => { if (dlg.open) dlg.close(); });
    }
    function open(p) {
      ensure(); pair = p; tab = 'a'; render();
      const url = new URL(location.href); url.searchParams.set('compare', p.key ?? 'pair');
      history.pushState({ compare: true }, '', url);
      dlg.showModal(); dlg.querySelector('[data-cmp="close"]').focus(); }
    return { open };
  })();


  // ---------- The spider (shared/spider) ----------
  // The cartoon spider of Onboarding, drawn after the mark: a round body, a slightly larger head with two dot eyes,
  // eight legs as arcs, a thread. Decoration only: aria-hidden, never focusable. `pose` is idle (hangs still; on hover
  // it blinks and sways), leave-up (climbs its thread out of the column, 700ms) or peek (comes up from the bottom edge,
  // blinks, waves a front leg and goes back, about 2.4 s). `thread` is how far the thread reaches above the head. Parts are groups so CSS can turn each leg about its joint.
  function spider(pose = 'idle', thread = 48) {
    const legs = [
      'M26 26 Q15 15 9 22', 'M25 31 Q13 26 7 33', 'M25 37 Q13 38 9 47', 'M27 42 Q20 49 18 57',
    ];
    const side = (k) => legs.map((d, i) => {
      const dd = k === 'r' ? d.replace(/(\d+(?:\.\d+)?) (\d+(?:\.\d+)?)/g, (m, x, y) => `${64 - x} ${y}`) : d;
      return `<path class="sp-leg sp-${k}${i + 1}" d="${dd}"/>`;
    }).join('');
    return `<svg class="spider-art" data-pose="${pose}" viewBox="0 -${thread} 64 ${thread + 72}" aria-hidden="true" focusable="false">
      <g class="sp-all">
        <line class="sp-thread" x1="32" y1="-${thread}" x2="32" y2="17"/>
        <line class="sp-thread-down" x1="32" y1="52" x2="32" y2="72"/>
        <g class="sp-swing">${side('l')}${side('r')}
          <ellipse class="sp-body" cx="32" cy="40" rx="10" ry="11"/>
          <circle class="sp-body" cx="32" cy="24" r="8.5"/>
          <g class="sp-eyes"><circle class="sp-eye" cx="28.6" cy="23.5" r="2.8"/><circle class="sp-eye" cx="35.4" cy="23.5" r="2.8"/>
            <circle class="sp-pupil" cx="29" cy="24.2" r="1.3"/><circle class="sp-pupil" cx="35" cy="24.2" r="1.3"/></g>
        </g>
      </g></svg>`;
  }

  // One bubble for every [data-tip]: on hover, focus and tap, kept 8px inside the window.
  // It is a popover, so it also stands above a menu and a dialog; `data-tip-cut` shows it only while the text of the
  // element (or of the part it names) is cut.
  function bubbles() {
    const b = document.createElement('div');
    b.className = 'tip-bubble'; b.id = 'tip-bubble'; b.setAttribute('role', 'tooltip'); b.popover = 'manual';
    b.setAttribute('aria-hidden', 'true');
    document.body.append(b);
    // A screen reader hears the text of a bubble without moving the focus: it is the description of its element.
    // The company of a row shows its whole name in a bubble while it is cut.
    const describe = () => {
      for (const co of document.querySelectorAll('.row .where .co:not([data-tip])')) { co.dataset.tip = co.textContent.trim(); co.setAttribute('data-tip-cut', ''); }
      for (const el of document.querySelectorAll('[data-tip]')) if (el.getAttribute('aria-description') !== el.dataset.tip) el.setAttribute('aria-description', el.dataset.tip);
    };
    describe();
    let queued = false;
    new MutationObserver(() => { if (!queued) { queued = true; requestAnimationFrame(() => { queued = false; describe(); }); } })
      .observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['data-tip'] });
    let on = null;
    const cut = (el) => {
      if (!el.hasAttribute('data-tip-cut')) return true;
      const part = (el.dataset.tipCut && el.querySelector(el.dataset.tipCut)) || el;
      return part.scrollWidth > part.clientWidth + 1 || part.scrollHeight > part.clientHeight + 1;
    };
    const place = () => {
      if (!on?.isConnected) return hide();
      const r = on.getBoundingClientRect(), w = b.offsetWidth, h = b.offsetHeight;
      const left = Math.max(8, Math.min(r.left, innerWidth - w - 8));
      const top = r.top - h - 6 < 8 ? Math.min(r.bottom + 6, innerHeight - h - 8) : r.top - h - 6;
      b.style.left = `${left}px`; b.style.top = `${top}px`;
    };
    const show = (el) => {
      if (!el.dataset.tip || !cut(el)) return hide();
      if (on !== el) hide();
      on = el; b.textContent = el.dataset.tip;
      // Shown last, it is the top of the top layer.
      if (b.matches(':popover-open')) b.hidePopover();
      b.showPopover();
      place();
    };
    function hide() {
      on = null;
      if (b.matches(':popover-open')) b.hidePopover();
    }
    const at = (e) => e.target.closest?.('[data-tip]');
    document.addEventListener('mouseover', (e) => { const el = at(e); if (el) { if (el !== on) show(el); } else if (on && !document.activeElement?.closest('[data-tip]')) hide(); });
    document.addEventListener('focusin', (e) => { const el = at(e); if (el) show(el); else hide(); });
    document.addEventListener('focusout', hide);
    // A tap may open a row or a section under the finger: the bubble follows its element.
    document.addEventListener('click', (e) => { const el = at(e); if (el) { show(el); setTimeout(place, 250); } else hide(); });
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') hide(); });
    document.addEventListener('scroll', hide, true);
    addEventListener('resize', hide);
  }
  document.addEventListener('DOMContentLoaded', bubbles);

  return { spider, shell, flow, demo, evalState: () => evalState, evalRun, evalAttention, toast, startEvaluate, stopEvaluate, pic, avatar, who, pill, st, dt, use, seg, bars, kv, steps, search, files, sideNav, SITES, site, placeRow, placeFact, relatedButton, related, compare };
})();
