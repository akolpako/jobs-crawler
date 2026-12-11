// The proposal for Prepare. Loaded after app.js and before the page's own script: every function here reads the
// data of the page (ROWS, CV, FIT, ADVICE…) when it is called, never when this file loads.
window.PrepLean = (() => {
  const q = (t) => String(t).replace(/"/g, '&quot;');
  const CHEVRON = '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4"/></svg>';
  // The disclosure of the company brief, for everything that is collapsed here.
  const more = (label, html) => `<details class="brief-more"><summary>${label}${CHEVRON}</summary>${html}</details>`;
  const sentences = (text) => text.split(/(?<=[.?!])(?<!e\.g\.)\s+/);
  const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;
  // A problem: one sentence and one button named after the fix, as a row of "Needs attention" on Digest.
  const problem = (st, label, text, action = '', alert = false) =>
    `<ul class="attn"><li>${App.st(st, label)}<span${alert ? ' role="alert"' : ''}>${text}</span>${action}</li></ul>`;
  const line = (kind, title, html, tip = title) => `<p class="cv-line">${App.st(kind, tip)}<span>${html}</span></p>`;
  const settings = (label) => `<a class="btn" href="settings.html?state=set#ai">${label}</a>`;

  // ---------- Data ----------
  // What was found in each vacancy, in the words and weights of Review, so the bubble of a score sums to the score.
  const FOUND = {
    apply: [
      [['Lead scope', 'Java, Spring, Kafka', 'Payments', 'Product company'], []],
      // No criterion speaks of office days as a minus: the chip would quote none, so there is none.
      [['Senior with ownership', 'Java, Spring', 'Product company'], []],
      [['Staff scope', 'Java, Spring, Kafka', 'Regulated systems'], []],
      [['Staff scope', 'Java, Spring', 'Transport'], []],
    ],
    closed: [[['Senior IC', 'Java, Spring, Kafka', 'Regulated systems'], ['Commute']]],
  };
  // The scores are the sums of what was found (Lean.weighted).
  const SCORE = { 'apply-1': 72, 'closed-0': 74 };
  function data() {
    for (const id of Object.keys(FOUND)) {
      const base = FOUND[id].length;
      ROWS[id].forEach((r, i) => {
        // A row of a long list (?state=many) is one of the real rows again, score included.
        const from = i < base ? i : (i - base) % base;
        const like = ROWS[id][from];
        if (i >= base) Object.assign(r, { score: like.score, facts: like.facts, lang: like.lang, flags: like.flags, shortlisted: like.shortlisted, summary: like.summary, fit: false });
        [r.found, r.against] = FOUND[id][from];
        r.score = SCORE[`${id}-${from}`] ?? r.score;
        // A mark is the agent's own note, under the name the hard rule has in Settings.
        r.flags = r.flags?.map((f) => ({ label: f.label === 'Office' ? 'Office days' : f.label, title: 'Unclear: the posting does not say how many days in the office' }));
        // "Not stated" is the default: the mark says it, the fact is not printed.
        r.facts = r.facts.filter(([, v]) => !v.startsWith('not stated'));
      });
    }
    // The strip and Digest count 2 to apply: the old preparations of the agent show with ?state=old or many.
    if (!has('many') && !has('old')) ROWS.apply = ROWS.apply.filter((r) => !r.was);
    // Review shortlisted the Winterthur posting of Halden Pay; its one similar posting is the Zürich one, still new
    // there (the LinkedIn posting merged into that one, not into this). Compare shows the two.
    const halden = ROWS.apply[0];
    Object.assign(halden, { place: at('Winterthur', 'winterthur'), posted: '12 Nov' });
    HALDEN.current = { self: true, site: 'jobs.ch', place: at('Winterthur', 'winterthur'), date: '12 Nov', role: halden.role, status: 'Shortlisted' };
    HALDEN.items = [{ site: 'jobs.ch', kind: 'parallel', place: at('Zurich', 'zurich'), date: '13 Nov', role: halden.role, status: 'New', why: 'Same text, another city' }];
    HALDEN_PAIR.a.status = ['New', 'violet'];
    WINTERTHUR_PAIR.b.status = ['Shortlisted', 'ok'];
    Object.assign(HALDEN_PAIR, { verdict: WINTERTHUR_PAIR.verdict, signals: WINTERTHUR_PAIR.signals, b: WINTERTHUR_PAIR.b, chunks: WINTERTHUR_PAIR.chunks });
    // A recommendation starts with a sentence that stands alone; the rest is behind "More".
    FIT.recs[1] = { ...FIT.recs[1], advice: 'Name stream processing on Kafka in the Halvorsen Logistics entry, if you built it.' };
    FIT.recs[2] = { ...FIT.recs[2], cq: '', advice: 'Move “Designed the event model of the billing platform” to the top of its entry. It answers the main ask of the vacancy.' };
    const pictures = FINDINGS.find(([, t]) => t === 'Pictures');
    if (pictures) pictures[2] = '<b>One picture:</b> an ATS loses the text in it.';
  }
  const weighted = (r) => Lean.weighted({ plus: r.found, minus: r.against, score: r.score });

  // A place not recognised yet: as the site wrote it, its bubble says so; no word beside it.
  const UNREC = 'Place not recognised yet';
  const placeRow = (p) => (p.at ? App.placeRow(p) : `<span class="unrec" data-tip="${UNREC}">${p.raw}</span>`);
  const placeFact = (p) => (p.at ? App.placeFact(p) : `<span class="unrec" tabindex="0" data-tip="${UNREC}">${p.raw}</span>`);
  // The score's bubble: when the vacancy reached this list, then what the score is summed from.
  const scoreTip = (r, l) => `${l.id === 'closed' ? `Closed ${r.closed}` : `Shortlisted ${r.shortlisted}`}. ${weighted(r)}`;

  // ---------- The list ----------
  // The row of Review: the score square, the role, company, place and date in one line, the counts at the right
  // edge. Nothing in a row takes the focus: the list is one stop of Tab.
  function counts(r) {
    const parts = [['p', '+', r.found], ['m', '−', r.against], ['q', '?', (r.flags ?? []).map((f) => f.label)]];
    return `<span class="counts">${parts.map(([cls, sign, list]) => list.length ? `<span class="${cls}" data-tip="${q(list.join(' · '))}">${sign}${list.length}</span>` : `<span class="${cls} none"></span>`).join('')}<span class="f none"></span></span>`;
  }
  function rowHtml(r, l) {
    const was = r.was ? `<span class="pill was" data-tip="${r.was === 'Prepared' ? 'The agent prepared this application' : 'The agent started to prepare this application'}">${r.was}</span>` : '';
    const when = l.id === 'closed' ? `closed ${r.closed}` : r.posted;
    return `<li class="row rated" tabindex="-1" data-id="${r.id}"><div class="head"><span class="rank ${band(r.score)}" data-tip="${scoreTip(r, l)}">${r.score}</span>
        <span class="title"><span class="role" data-tip="${q(r.role)}" data-tip-cut>${r.role}</span><span class="where"><span class="co">${r.company}, ${placeRow(r.place).replace(/ tabindex="0"/g, '')}</span><span class="when"> · ${when}</span>${was}</span></span>
        ${counts(r)}</div>
      <p class="outcome"><span class="text"></span></p></li>`;
  }

  // What stands between the heading of a list and its rows: the period of the list, and the CV when it is the problem.
  function listHead(l) {
    document.getElementById('title').innerHTML = l.id === 'closed' ? `${l.name}<small>last 30 days</small>` : l.name;
    document.getElementById('rule').hidden = true;
    let attn = document.getElementById('cv-attn');
    if (!attn) { attn = document.createElement('div'); attn.id = 'cv-attn'; document.querySelector('.listcol .page-head').after(attn); }
    const to = (label) => `<a class="btn" href="#cv" data-list="cv">${label}</a>`;
    attn.innerHTML = l.id === 'closed' ? ''
      : !CV ? problem('idle', 'No CV', 'No CV yet: vacancies are not compared with it.', to('Add CV'))
      : has('scan') ? problem('fail', 'Not read', 'Your CV has no text: vacancies are not compared with it.', to('Upload a text PDF')) : '';
    const keys = document.getElementById('keys');
    keys.removeAttribute('aria-hidden');
    keys.insertAdjacentHTML('beforeend', '<span><kbd>?</kbd> hide</span><button type="button" class="keys-hide" data-keys="hide" aria-controls="keys">Hide</button>');
    sayKeys();
  }

  // ---------- A call of the model, in one of its states ----------
  function advice(what, state, done, price) {
    const cost = `About ${price} with Sonnet 5.5 (Settings → AI)`;
    const ask = (label, cls = '', tip = cost) => `<button type="button" class="btn ${cls}" data-act="advise" data-tip="${tip}">${label}</button>`;
    switch (state) {
      case 'no-key': return problem('idle', 'No API key', 'Recommendations need an API key.', settings('Add key'));
      case 'advice-off': return problem('idle', 'Off', 'CV advice is off: your CV is sent nowhere.', settings('Turn on'));
      case 'none': return `<div class="rec-foot">${ask('Get recommendations', 'primary', `${what === 'general' ? 'Claude reads your CV' : 'Claude reads the vacancy next to your CV'}. ${cost}`)}</div>`;
      case 'running': return line('run', 'Running', 'Claude is reading your CV…', 'Running: about half a minute; you can leave the page');
      case 'busy': return line('run', 'Running', 'Claude is reading your CV, started in another tab…', 'Running: about half a minute; you can leave the page');
      case 'interrupted': return problem('warn', 'Interrupted', 'Recommendations stopped: the server went down during the check.', ask('Try again'));
      case 'key-error': return problem('fail', 'Failed', 'Recommendations stopped: Anthropic rejected the API key.', settings('Replace key'));
      case 'billing': return problem('fail', 'Failed', 'Recommendations stopped: Anthropic refused because of billing.', settings('Check billing'));
      case 'unavailable': return problem('warn', 'Failed', 'Recommendations stopped: Anthropic is not available now.', ask('Try again'));
      case 'rate-limited': return problem('warn', 'Limited', 'Recommendations stopped: Anthropic limits the requests of this key.', ask('Try again', '', `In about a minute. ${cost}`));
      default: return `${done}<div class="rec-foot"><span tabindex="0" data-tip="${state === 'by-agent' ? 'By the agent, /jobs prepare' : `By Sonnet 5.5 for ${price}`}">Checked 6 Dec</span>${ask('Check again')}</div>`;
    }
  }

  // A recommendation: what it is about, one sentence, and behind "More" only what the sentence does not say.
  const quote = (text, from) => text ? `<q><span class="from">${from}</span>${text}</q>` : '';
  const rest = (list) => list.filter(Boolean).map((t) => `<p class="problem">${t}</p>`).join('');
  const rec = (about, prio, sentence, hidden) => `<li><p><span class="pill ${prio === 'high' ? 'high' : ''}" tabindex="0" data-tip="Priority: ${prio}">${prio === 'high' ? '<span class="dot" aria-hidden="true"></span>' : ''}${about}</span> ${sentence}</p>
      ${hidden ? more(`More<span class="sr-only"> on ${about}</span>`, hidden) : ''}</li>`;
  function generalRecs() {
    return `<ol class="recs">${GENERAL.map((g) => {
      const [first, ...others] = sentences(g.advice);
      const [lead, example] = first.split(', e.g. ');
      return rec(g.area, g.prio, example ? `${lead}.` : lead, quote(g.quote, 'Your CV') + rest([g.problem, example && `For example: ${example}`, ...others]));
    }).join('')}</ol>`;
  }
  function fitRecs() {
    return `<ol class="recs">${FIT.recs.map((g) => {
      const [first, ...others] = sentences(g.advice);
      return rec(g.kind, g.prio, first, quote(g.vq, 'The vacancy') + quote(g.cq, 'Your CV') + rest(others));
    }).join('')}</ol>`;
  }

  // Checks: what differs is a line; what passed is a count that opens.
  function checks(list, passed) {
    const lineOf = ([kind, title, html]) => {
      const [first, ...others] = sentences(html);
      // What the sentence leaves out is in the bubble of its icon.
      return line(kind, title, first, others.length ? `${title}: ${others.join(' ').replace(/<[^>]+>/g, '')}` : title);
    };
    const ok = list.filter(passed), open = list.filter((c) => !passed(c));
    return (open.length ? `<ul class="findings">${open.map((c) => `<li>${lineOf(c)}</li>`).join('')}</ul>` : '') +
      (ok.length ? more(`${plural(ok.length, 'check', 'checks')} passed`, `<ul class="findings">${ok.map(([k, t, h]) => `<li>${line(k, t, h)}</li>`).join('')}</ul>`) : '');
  }

  // ---------- The CV for one vacancy ----------
  function cvFit(r) {
    const state = r.fit ? ADVICE : (ADVICE === 'done' || ADVICE === 'by-agent' ? 'none' : ADVICE);
    const byModel = state === 'done' || state === 'by-agent';
    const words = byModel ? FIT.keywords : SHAPE_WORDS;
    const first = (a, b) => (a[1] === 'required' ? 0 : 1) - (b[1] === 'required' ? 0 : 1);
    const found = words.filter((w) => w[2]).sort(first), missing = words.filter((w) => !w[2]).sort(first);
    // What the vacancy requires carries a dot and stands first, not by its colour alone.
    const chip = ([t, weight], cls, tip) => {
      const says = [weight ? `${weight[0].toUpperCase()}${weight.slice(1)} by the vacancy` : '', tip].filter(Boolean).join('. ');
      const dot = weight === 'required' ? '<span class="dot" aria-hidden="true"></span>' : '';
      return says ? `<span class="chip ${cls} ${weight ?? ''}" tabindex="0" data-tip="${says}">${dot}${t}</span>` : `<span class="chip ${cls}">${t}</span>`;
    };
    const picked = byModel ? 'Words of the vacancy picked by Claude; a dot marks what it requires' : 'Technical words of the vacancy, found without a model';
    const row = (label, list, cls, tip) => list.length ? `<div><dt tabindex="0" data-tip="${picked}">${label}</dt><dd class="chips">${list.map((w) => chip(w, cls, tip)).join('')}</dd></div>` : '';
    const list = [
      r.lang === 'German' ? ['info', 'Language', '<b>The vacancy is in German, your CV in English.</b>'] : ['ok', 'Language', '<b>Both in English.</b>'],
      r.fit ? ['ok', 'Headline', '<b>Your headline names the role.</b>'] : ['info', 'Headline', `<b>The top of your CV does not name the role</b> “${r.role}”.`],
    ];
    return `<section><dl class="fit-words">${row('In your CV', found, 'found')}${row('Not in your CV', missing, 'gap', 'Add it only if you have the experience behind it')}</dl>
        <div class="fit-checks">${checks(list, ([kind]) => kind === 'ok')}</div></section>
      <section><h4>Recommendations</h4>${advice('vacancy', state, fitRecs(), '$0.05')}</section>`;
  }

  // ---------- The vacancy: the pane of Review ----------
  const markChip = (f) => `<span class="chip mk" tabindex="0" data-tip="${q(f.title)}"><span class="sr-only">Unclear: </span>${f.label}</span>`;
  function reading(r, l) {
    const b = band(r.score);
    // The facts of Review; the day it was shortlisted or closed is in the bubble of the score.
    const facts = [['Posted', r.posted], ['Location', placeFact(r.place)], ...r.facts, ['Source', r.sources.map((s) => `<a href="#">${s}</a>`).join(', ')]];
    // A fact the sentence of the brief already says is not repeated under it.
    const said = (text, list) => list.filter(([, v]) => !text.split(/(?<=\.)\s+/)[0].includes(v.split(' ')[0]));
    const brief = BRIEFS[r.company] && [BRIEFS[r.company][0], said(...BRIEFS[r.company])];
    return `<section><h4 class="why-head">Why ${BAND[b][0]}<span class="sr-only">, score</span> <span class="rank sm ${b}" tabindex="0" data-tip="${scoreTip(r, l)}">${r.score}</span></h4>
        <div class="chips">${r.found.map((t) => Lean.chip(t, 'p')).join('')}${r.against.map((t) => Lean.chip(t, 'm')).join('')}</div>
        ${r.flags?.length ? `<div class="chips">${r.flags.map(markChip).join('')}</div>` : ''}</section>
      <section><dl class="grid-facts">${facts.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl></section>
      <section><h4>Company</h4><div class="company-card">${brief ? Lean.brief(brief)
        : '<p class="none">No brief yet. The agent writes one when it rates a vacancy that can reach a better group.</p>'}</div></section>
      <section><h4>Vacancy text</h4><div class="text"><p>${r.summary}</p>
        <p><b>What you bring</b></p><ul><li>Seven or more years of backend development on the JVM</li><li>Java 21, Spring Boot, Kafka Streams in production</li><li>Terraform; on-call about one week in six</li><li>Fluent English; German is an advantage</li></ul></div></section>`;
  }

  // ---------- The pane ----------
  // What a decision leaves in the pane: the sentence and the screen that has the vacancy now.
  const DONE = {
    applied: { text: 'Applied today.', to: ['Show in Applied', 'applied.html'] },
    rejected: (label, back) => back ? { text: `Rejected: ${label}.`, to: ['Show in Rejected', 'review.html#rejected'] } : { text: `Rejected: ${label}; it cannot go back to Review.` },
  };
  function paneHtml(r, l) {
    const similar = r.group ? `<span class="rel">${App.relatedButton(r.group.items.length)}</span>` : '';
    const reasons = '<div class="reasons"><p>Why reject it? <span>Press a number, Esc cancels.</span></p><ul>' +
      REASONS.map(([k, label], i) => `<li><button type="button" class="btn" data-reason="${k}">${label} <kbd>${i + 1}</kbd></button></li>`).join('') + '</ul></div>';
    const done = decided.get(r.id);
    const actions = done
      ? `<p class="state-note" role="note">${App.st(done.ok ? 'ok' : 'idle', done.ok ? 'Applied' : 'Rejected')}<span>${done.html.text}</span></p>${done.html.to ? `<a class="btn" href="${done.html.to[1]}">${done.html.to[0]}</a>` : ''}${btn('Open', 'o', 'o')}`
      : l.id === 'closed' ? btn('Open', 'o', 'o')
      : btn('Mark applied', 'applied', '', 'primary') + btn('Reject', 'x', 'x') + btn('Open', 'o', 'o');
    // Without a CV that can be read there is nothing to compare: the pane is the vacancy alone.
    const whole = l.id === 'closed' || !CV || has('scan');
    // Under the tapped row on a phone the row is the head: "N similar" stands among the actions, as in Review.
    const head = inline() ? '' : `<div class="pane-head">${App.avatar(r.company)}<div><h3>${r.role}</h3><p>${r.company}</p></div>${similar}</div>`;
    return `${head}<div class="actions">${actions}${inline() && r.group ? App.relatedButton(r.group.items.length) : ''}</div>${done || l.id === 'closed' ? '' : reasons}
      ${whole ? reading(r, l) : tabs(r, l)}`;
  }
  function tabs(r, l) {
    const tab = (id, label) => `<button type="button" role="tab" id="tab-${id}" data-tab="${id}" aria-controls="tabpanel" aria-selected="${paneTab === id}" tabindex="${paneTab === id ? 0 : -1}">${label}</button>`;
    return `<div class="pane-tabs" role="tablist" aria-label="This vacancy">${tab('cv', 'CV for this vacancy')}${tab('vacancy', 'Vacancy')}</div>
      <div role="tabpanel" id="tabpanel" aria-labelledby="tab-${paneTab}">${paneTab === 'cv' ? cvFit(r) : reading(r, l)}</div>`;
  }

  // ---------- Your CV ----------
  const NOT_TAKEN = {
    'upload-type': 'the file is not a PDF or .docx',
    'upload-size': 'the file is larger than 5 MB',
    'upload-pages': 'the file has more than 10 pages',
    'upload-locked': 'the PDF is locked with a password',
  };
  const PASSED = new Set(['Language', 'Length', 'Size']);
  function cvHtml() {
    if (loadError) return `<h2>Your CV</h2><div class="cv-load">${problem('fail', 'Failed', 'Your CV did not load: the server did not answer.', btn('Try again', 'retry'), true)}</div>`;
    const reading = has('uploading') ? line('run', 'Reading', 'Reading CV_Mira_Beispiel.pdf…') : '';
    if (!CV) {
      const err = uploadError ? `<p class="err" role="alert">Not added: ${NOT_TAKEN[uploadError]}.</p>` : '';
      return `<h2>Your CV</h2><div class="cv-drop"><h3>Add your CV</h3><p>Drop a PDF or .docx here, up to 5 MB.</p>
          ${has('uploading') ? reading : '<button type="button" class="btn primary" data-act="upload">Choose file</button>'}${err}</div>`;
    }
    const err = uploadError ? problem('fail', 'Not replaced', `Not replaced: ${NOT_TAKEN[uploadError]}.`, btn('Choose another file', 'replace'), true) : '';
    const changed = has('changed') ? problem('warn', 'Changed', 'Your CV changed in another tab: this is the stored one.') : '';
    const scan = has('scan');
    const findings = scan
      ? problem('fail', 'Not read', 'No text read: the pages are pictures, so an ATS sees an empty file.', btn('Upload a text PDF', 'replace'))
      : checks(FINDINGS, ([kind, title]) => kind === 'ok' || PASSED.has(title));
    return `<h2>Your CV</h2>
      <div class="cv-file"><span class="doc" aria-hidden="true">${DOCX ? 'DOCX' : 'PDF'}</span><div><b>${CV.name}</b>
        <span>${CV.pages ? `${CV.pages} pages · ` : ''}${CV.size} · added ${CV.uploaded}</span></div></div>
      <div class="cv-acts">${btn(DOCX ? 'Download' : 'Open ↗', 'open-cv', '', '', `data-tip="${DOCX ? 'A browser cannot show a Word file: it is downloaded' : 'Opens the PDF in a new tab'}"`)}${scan ? '' : btn('Show parsed text', 'text')}
        ${has('uploading') ? '' : btn('Replace…', 'replace')}${btn('Delete', 'delete')}</div>${reading}${err}${changed}
      <section><h3>What an ATS sees</h3>${findings}</section>
      ${scan ? '' : `<section><h3>Recommendations</h3>${advice('general', ADVICE, generalRecs(), '$0.04')}</section>`}`;
  }

  // ---------- Views ----------
  const navItems = () => [{ id: 'cv', name: 'Your CV' }, ...LISTS.map((l) => ({ id: l.id, name: l.name, n: count(l.id) }))];
  // The views of a phone as the lists of Review: chips with their whole names, the other list behind a menu.
  function segments() {
    // A zero is not printed, in the side panel and in the chips alike.
    for (const n of document.querySelectorAll('#nav .n.zero')) n.textContent = '';
    const here = (id) => (list ? list.id === id : id === 'cv');
    const n = (id) => (id === 'cv' || !count(id) ? '' : `<span class="n">${count(id)}</span>`);
    const chip = (id, name) => `<button type="button" class="pchip" data-view="${id}" ${here(id) ? 'aria-current="page"' : ''}>${name}${n(id)}</button>`;
    const others = LISTS.filter((l) => l.other), picked = others.find((l) => here(l.id));
    const all = others.reduce((s, l) => s + count(l.id), 0);
    const nav = document.getElementById('pnav');
    nav.innerHTML = chip('cv', 'Your CV') + LISTS.filter((l) => !l.other).map((l) => chip(l.id, l.name)).join('') +
      `<div class="other"><button type="button" class="other-btn ${picked ? 'is-picked' : ''}" popovertarget="pnav-other" aria-haspopup="menu" aria-expanded="false" ${picked ? 'aria-current="page"' : ''}>
        <span class="name">${picked ? picked.name : 'Other'}</span>${picked ? n(picked.id) : all ? `<span class="n">${all}</span>` : ''}<span aria-hidden="true">▾</span></button>
        <div class="other-menu" role="menu" id="pnav-other" aria-label="Other lists" popover>${others.map((l) => `<button type="button" role="menuitemradio" aria-checked="${here(l.id)}" data-view="${l.id}"><span class="name">${l.name}</span>${n(l.id)}</button>`).join('')}</div></div>`;
    const btn = nav.querySelector('.other-btn'), menu = nav.querySelector('.other-menu');
    menu.addEventListener('toggle', (e) => {
      btn.setAttribute('aria-expanded', String(e.newState === 'open'));
      if (e.newState !== 'open') return;
      const r = btn.getBoundingClientRect();
      menu.style.top = `${r.bottom + 4}px`;
      menu.style.left = `${Math.max(8, Math.min(r.left, innerWidth - menu.offsetWidth - 8))}px`;
      menu.querySelector('[aria-checked=true], [role=menuitemradio]')?.focus();
    });
    menu.addEventListener('click', () => menu.hidePopover());
  }

  // ---------- The pane under the tapped row on a phone, the list one stop of Tab ----------
  const narrow = matchMedia('(max-width: 899px)');
  const inline = () => narrow.matches;
  // After every drawing of the pane: on a phone it moves into the current row, otherwise it stands beside the list;
  // with nothing to show there is no pane.
  // Held once: a list drawn again takes the pane out of the page with the row it stood in.
  let paneEl = null;
  function placed(r) {
    const sheetEl = document.getElementById('sheet');
    paneEl ??= document.getElementById('pane');
    sheetEl.classList.toggle('no-pane', !r);
    const rowsEl = [...document.querySelectorAll('#list .row')];
    rowsEl.forEach((li) => { li.tabIndex = li.classList.contains('is-current') ? 0 : -1; });
    if (rowsEl.length && !rowsEl.some((li) => li.tabIndex === 0)) rowsEl[0].tabIndex = 0;
    for (const li of document.querySelectorAll('#list .row.has-pane')) li.classList.remove('has-pane');
    const li = r && inline() && rowsEl.find((x) => x.classList.contains('is-current'));
    if (li) { li.classList.add('has-pane'); li.append(paneEl); return; }
    if (paneEl.parentElement !== sheetEl) sheetEl.querySelector('.listcol').after(paneEl);
  }
  function watch(redraw) {
    narrow.addEventListener('change', redraw);
    // Arrows, Home and End move in the list while a row has the focus.
    document.addEventListener('keydown', (e) => {
      if (!e.target.matches?.('#list .row') || e.metaKey || e.ctrlKey || e.altKey) return;
      const rowsEl = [...document.querySelectorAll('#list .row')];
      const at = rowsEl.indexOf(e.target);
      const to = { ArrowDown: at + 1, ArrowUp: at - 1, Home: 0, End: rowsEl.length - 1 }[e.key];
      if (to === undefined) return;
      e.preventDefault();
      if (to >= 0 && to < rowsEl.length) select(to, true);
    });
  }

  // ---------- Questions and the text window ----------
  const ASK = {
    applied: (r) => ['Mark as applied?', `${r.role} at ${r.company} moves to Applied, dated today. This cannot be taken back.`, 'Mark applied'],
    replace: (name) => ['Replace your CV?', `${name} replaces ${CV.name}. Its checks run again; recommendations for ${CV.vacancies} vacancies are removed.`, 'Replace'],
    delete: () => ['Delete your CV?', `The file, its checks and the recommendations for ${CV.vacancies} vacancies are deleted. This cannot be taken back.`, 'Delete'],
  };
  const TEXT_HEAD = '<header><div><h2>Your CV as an ATS reads it</h2><p>Marked: characters it could not read.</p></div><button type="button" class="btn" data-close>Close</button></header>';

  // ---------- Collapsed help: the stage hint and the key strip, as on Review ----------
  const sheet = () => document.getElementById('sheet');
  function sayKeys() {
    for (const b of document.querySelectorAll('[data-keys]')) b.setAttribute('aria-expanded', String(!sheet().classList.contains('keys-off')));
  }
  function setKeys(open) {
    sheet().classList.toggle('keys-off', !open);
    sayKeys();
    document.querySelector(open ? '.keys-hide' : '.keys-show')?.focus({ preventScroll: true });
  }
  function help() {
    const card = document.querySelector('.side .card.collect');
    card.classList.add('stage-hint'); card.setAttribute('aria-label', 'What to do here');
    card.innerHTML = `<h2><button type="button" class="hint-toggle" aria-expanded="false" aria-controls="stage-hint-text">Your turn${CHEVRON}</button></h2>
      <p class="hint" id="stage-hint-text" style="margin:8px 0 0" hidden>Send each application yourself, then mark it as applied. One CV serves every application: Your CV checks it without a model and, with an API key, Claude recommends what to change. The agent does the same with /jobs prepare.</p>`;
    const toggle = card.querySelector('.hint-toggle'), text = card.querySelector('.hint');
    toggle.addEventListener('click', () => { const open = toggle.getAttribute('aria-expanded') !== 'true'; toggle.setAttribute('aria-expanded', String(open)); text.hidden = !open; });

    sheet().classList.add('keys-off');
    sheet().insertAdjacentHTML('beforeend', '<button type="button" class="keys-show" data-keys="show" aria-controls="keys">Keys <kbd>?</kbd></button>');
    document.addEventListener('click', (e) => { const b = e.target.closest('[data-keys]'); if (b) setKeys(b.dataset.keys === 'show'); });
    addEventListener('keydown', (e) => {
      if (e.key !== '?' || !list || e.target.closest('input, textarea, select, [contenteditable], dialog')) return;
      setKeys(sheet().classList.contains('keys-off'));
    });
    sayKeys();
    // Nothing to apply to: the stage says so in its bubble too.
    if (has('empty')) for (const a of document.querySelectorAll('.strip [data-stage="prepare"] a')) { a.dataset.tip = 'Prepare: nothing to apply'; a.setAttribute('aria-label', a.dataset.tip); }
  }

  return { data, rowHtml, listHead, paneHtml, cvHtml, navItems, segments, placed, watch, DONE, ASK, TEXT_HEAD, help };
})();
