// Evaluate: the proposal. Nothing here runs under ?v=now: evaluate.html starts it only while window.LEAN is set.
// Loaded after lean.js and app.js. Invented data only; the numbers are those of Digest and Review
// (149 filtered by hard rules, 15 rated, 2 wait for evaluation, both skipped by the built-in evaluation).
window.LeanEvaluate = (() => {
  const q = (t) => String(t).replace(/"/g, '&quot;');
  // Links drawn after the page has loaded keep the version themselves.
  const to = (page, hash) => `${page}.html?v=new#${hash}`;
  const CHEVRON = '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4"/></svg>';
  const RED_FLAG = '<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 21V4M5 4h11l-2 4 2 4H5"/></svg>';
  const narrow = matchMedia('(max-width: 1179px)');
  // Under 900px the pane opens inside the list, under the picked row, as Review's row does.
  const phone = matchMedia('(max-width: 899px)');
  const MANY = new URLSearchParams(location.search).get('state') === 'many';
  let sheet;

  // ---------- The sheet: a list that is one Tab stop, the pane, the key strip behind "Keys ?" ----------
  const KEYS = `<div class="keys" id="keys"><span><kbd>j</kbd><kbd>k</kbd> move</span><span><kbd>o</kbd> open</span><span><kbd>?</kbd> hide</span>
      <button type="button" class="keys-hide" data-keys="hide" aria-controls="keys" aria-label="Hide key hints">Hide</button></div>
    <button type="button" class="keys-show" data-keys="show" aria-controls="keys">Keys <kbd>?</kbd></button>`;
  let keysOff = true;
  function setKeys(open, focus) {
    keysOff = !open;
    sheet.classList.toggle('keys-off', keysOff);
    for (const b of sheet.querySelectorAll('[data-keys]')) b.setAttribute('aria-expanded', String(open));
    if (focus) sheet.querySelector(open ? '.keys-hide' : '.keys-show').focus({ preventScroll: true });
  }

  let move = () => {};
  // view: { title, label, toolbar, top, body (html whose .row elements are the options), foot, pane(i), start }
  function sheetView(view) {
    const some = view.body.includes('class="row');
    sheet.className = 'sheet' + (keysOff ? ' keys-off' : '');
    sheet.innerHTML = `<div class="listcol"><div class="page-head"><div><h2 id="list-title">${view.title}</h2></div></div>
        ${attention()}${view.toolbar ?? ''}${view.top ?? ''}
        ${some ? `<div class="panel" role="listbox" aria-labelledby="list-title">${view.body}</div>${view.foot ? `<div class="dt-foot"><span>${view.foot}</span></div>` : ''}`
          : '<div class="panel"><p class="note">Nothing here yet.</p></div>'}</div>
      <aside class="pane" id="pane" aria-label="${view.label}"></aside>${KEYS}`;
    setKeys(!keysOff);
    const rows = [...sheet.querySelectorAll('.row')];
    const pane = sheet.querySelector('#pane');
    // Inside the list the pane is no option of a listbox: on a phone the list is a plain list.
    const slot = document.createElement('li');
    slot.className = 'pane-slot';
    slot.setAttribute('role', 'none');
    if (phone.matches) {
      sheet.querySelector('.panel[role=listbox]')?.removeAttribute('role');
      for (const el of sheet.querySelectorAll('.panel [role]')) el.removeAttribute('role');
      for (const li of rows) li.removeAttribute('aria-selected');
    }
    let current = 0;
    // The list is one stop of Tab: the current row takes it, j / k and the arrows move it.
    const pick = (i, how = {}) => {
      current = Math.max(0, Math.min(rows.length - 1, i));
      rows.forEach((li, n) => {
        li.classList.toggle('is-current', n === current);
        if (!phone.matches) li.setAttribute('aria-selected', String(n === current));
        li.tabIndex = n === current ? 0 : -1;
      });
      pane.innerHTML = view.pane(current);
      pane.scrollTop = 0;
      view.picked?.(current);
      if (phone.matches) { slot.append(pane); rows[current].after(slot); }
      if (how.focus) rows[current].focus();
      else if (how.key) rows[current].scrollIntoView({ block: 'nearest' });
      // Under 1180px the pane stands under the list: a tap on a row brings it into view (on a phone the row it opens under).
      if (how.tap && narrow.matches) (phone.matches ? rows[current] : pane).scrollIntoView({ block: 'start' });
    };
    sheet.querySelector('.listcol').onclick = (e) => { const li = e.target.closest('.row'); if (li) pick(rows.indexOf(li), { tap: true }); };
    move = (to, e) => {
      if (!rows.length) return;
      // The focus follows the row unless it is at work elsewhere (a chip of the pane, a segment).
      const free = document.activeElement === document.body || document.activeElement.closest('.row');
      pick(to === 'first' ? 0 : to === 'last' ? rows.length - 1 : current + to, { focus: !!free, key: true });
      e.preventDefault();
    };
    if (rows.length) pick(view.start ?? 0);
  }

  function keydown(e) {
    if (e.target.closest('input, textarea, select, [contenteditable]') || e.metaKey || e.ctrlKey || e.altKey) return;
    if (e.key === '?') return setKeys(keysOff);
    if (e.key === 'j') return move(1, e);
    if (e.key === 'k') return move(-1, e);
    if (!e.target.closest('.row')) return;
    if (e.key === 'ArrowDown') move(1, e);
    else if (e.key === 'ArrowUp') move(-1, e);
    else if (e.key === 'Home') move('first', e);
    else if (e.key === 'End') move('last', e);
  }

  // ---------- Parts shared by the vacancy views ----------
  // A row as Review draws it: the role, then company, place and date in one line; on the right only what differs.
  const row = (r, lead, right, date) => `<li class="row" role="option" aria-selected="false" tabindex="-1"><div class="head">${lead}
      <span class="title"><span class="role">${r.role}</span><span class="where"><span class="co">${r.company}, ${r.city}</span><span class="when"> · ${date}</span></span></span>
      <span class="right">${right}</span></div></li>`;
  const table = (html) => `<div class="table" role="none"><ol role="none">${html}</ol></div>`;
  const head = (r) => `<div class="pane-head">${App.avatar(r.company)}<div><h3>${r.role}</h3><p>${r.company}</p></div></div>`;
  const facts = (list) => `<section><dl class="grid-facts">${list.filter(Boolean).map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl></section>`;
  const place = (r) => ['Location', App.placeFact({ raw: r.city, at: [{ name: r.city }] })];
  const source = (r) => ['Source', `<a href="#">${r.source}</a>`];
  // A fact whose detail (the time, the version of the criteria) is in its bubble.
  const tipped = (text, tip) => `<span tabindex="0" data-tip="${q(tip)}">${text}</span>`;
  const btn = (label, attr = '', k = '') => `<button type="button" class="btn" ${attr}>${label}${k ? ` <kbd>${k}</kbd>` : ''}</button>`;
  const markChip = (f) => `<span class="chip ${f.system ? 'note' : 'mk'}" tabindex="0" data-tip="${q(f.title)}"><span class="sr-only">${f.system ? 'Note: ' : 'Unclear: '}</span>${f.label}</span>`;
  const marks = (r) => r.flags?.length ? `<div class="chips">${r.flags.map(markChip).join('')}</div>` : '';
  const text = (r, inner = '') => `<div class="text"><p>${r.summary ?? `${r.company} is looking for a ${r.role} in ${r.city}.`}</p>
      <p><b>What you bring</b></p><ul><li>Several years of backend development on the JVM</li>${inner}<li>Experience with Spring Boot and relational databases</li></ul>
      <p><b>What we offer</b></p><ul><li>Permanent contract, 80–100%</li><li>Five weeks of holiday</li></ul></div>`;
  // A problem or a notice: the row of "Needs attention" of Digest, one sentence and at most one button named after the fix.
  const notice = (kind, label, sentence, action = '') => `<ul class="attn"><li>${App.st(kind, label)}<span>${sentence}</span>${action}</li></ul>`;
  // A stopped built-in evaluation (?eval=key-error and the others) stands above every list of the stage.
  function attention() {
    const a = App.evalAttention();
    if (!a) return '';
    const action = a.run ? `<button type="button" class="btn" data-attn-run>${a.to}</button>` : `<a class="btn" href="${to('settings', a.href.split('#')[1])}">${a.to}</a>`;
    return notice(a.st, a.label, a.text, action).replace('<span>', '<span role="alert">');
  }
  const segs = (id, items, active) => `<div class="toolbar" data-seg="${id}">${App.seg(items.map(([label, n]) => [label, n || undefined]), active)}`;
  const picked = { rated: 0, waiting: 0, runs: 0 };

  // ---------- Filtered ----------
  // The hard rules of the criteria: the name the lists are split by, and the whole rule for the bubble.
  // The four of the default state quote Settings → Criteria; the rest exist only in ?state=many.
  const RULES = {
    language: ['Language', 'Language. Rejects when: German or French at B2 or above explicitly required'],
    level: ['Level', 'Level. Rejects when: Junior, Mid'],
    office: ['Office days', 'Office days. Rejects when: Outside Bern, 4 or 5 office days a week explicitly required'],
    contract: ['Contract', 'Contract. Rejects when: Temporary, freelance, contracting'],
    salary: ['Salary', 'Salary. Rejects when: the stated ceiling is below the target'],
    sector: ['Sector', 'Sector. Rejects when: gambling, tobacco or weapons'],
    travel: ['Travel', 'Travel. Rejects when: more than a fifth of the working time'],
    permit: ['Work permit', 'Work permit. Rejects when: the employer sponsors none'],
  };
  // A mark of a hard rule says the rule's "Unclear when"; a mark of the agent is its own note.
  const OFFICE_MARK = { label: 'Office days', title: 'Unclear: the office mode is not stated' };
  const AGENT_MARK = (label) => ({ label, title: "Unclear: the agent's own note" });
  const COUNTS = MANY ? { language: 55, level: 41, office: 28, contract: 19, salary: 3, sector: 2, travel: 1, permit: 0 }
    : { language: 58, level: 43, office: 29, contract: 19 };
  const CRITERIA = Object.keys(COUNTS);
  const FILTERED_ALL = 149;
  // `found` is what the chip says: the thing in the vacancy, not the rule.
  const FILTERED = [
    { role: 'Senior Java Entwickler (m/w/d)', company: 'Thunersee Versicherung AG', city: 'Thun', date: '14 Nov', key: 'language', found: 'German required',
      quote: 'Verhandlungssichere Deutschkenntnisse in Wort und Schrift sind zwingend erforderlich.', source: 'jobs.ch', version: 3,
      flags: [OFFICE_MARK, AGENT_MARK('Client name not given')] },
    { role: 'Java Developer', company: 'Kessler Consulting Partners', city: 'Zürich', date: '14 Nov', key: 'level', found: '1–3 years',
      quote: 'You have 1–3 years of professional experience in software development.', source: 'jobs.ch', version: 3 },
    { role: 'Senior Backend Engineer', company: 'Morgenhorn Trading AG', city: 'Genève', date: '13 Nov', key: 'office', found: 'Office 5 days',
      quote: 'This role is based in our Geneva office five days a week.', source: 'LinkedIn', version: 3 },
    { role: 'Lead Engineer Core Banking', company: 'Lindwurm Privatbank AG', city: 'Zürich', date: '13 Nov', key: 'contract', found: 'Temporary, 6 months',
      quote: 'Temporary assignment for 6 months via our staffing partner.', source: 'jobs.ch', version: 3 },
    { role: 'Software Engineer Java', company: 'Aareblick Health AG', city: 'Bern', date: '12 Nov', key: 'language', found: 'German and French',
      quote: 'Sie sprechen fliessend Deutsch und Französisch.', source: 'jobs.ch', version: 2 },
    ...(MANY ? [
      { role: 'Backend Developer Java', company: 'Pilatusblick Software AG', city: 'Luzern', date: '12 Nov', key: 'salary', found: 'Ceiling CHF 95k',
        quote: 'The salary range for this position is CHF 85,000 to 95,000 a year.', source: 'swissdevjobs', version: 3 },
      { role: 'Senior Java Engineer, Betting Platform', company: 'Rheinknie Gaming AG', city: 'Basel', date: '11 Nov', key: 'sector', found: 'Online betting',
        quote: 'We run an online sports betting platform for the Swiss market.', source: 'jobs.ch', version: 3 },
      { role: 'Solution Engineer Java', company: 'Jurablick Automation AG', city: 'Biel', date: '11 Nov', key: 'travel', found: 'Travel 40%',
        quote: 'You travel to customer sites for up to 40% of your working time.', source: 'jobs.ch', version: 3 },
    ] : []),
  ];
  function filteredView(key) {
    const rows = key ? FILTERED.filter((r) => r.key === key) : FILTERED;
    sheetView({
      title: key ? RULES[key][0] : 'Filtered',
      label: 'Selected vacancy',
      // A list of one rule does not repeat the rule on every row.
      body: table(rows.map((r) => row(r, App.avatar(r.company), key ? '' : App.pill(RULES[r.key][0], 'warn'), r.date)).join('')),
      foot: `${rows.length} of ${key ? COUNTS[key] : FILTERED_ALL}, newest first`,
      pane: (i) => {
        const r = rows[i];
        // One statement of the reason: what was found, the rule in its bubble, the sentence it was found in.
        return `${head(r)}
          <div class="actions">${btn('Evaluate again', 'data-again="one"')}${btn('Open', '', 'o')}</div>
          <section><h4>Why filtered</h4><div class="chips">${`<span class="chip m" tabindex="0" data-tip="${q(RULES[r.key][1])}">${r.found}</span>`}</div>
            <blockquote class="quote">${r.quote}</blockquote>${marks(r)}</section>
          ${facts([place(r), ['Filtered', tipped(r.date, `${r.date} 06:12, criteria version ${r.version}`)],
            r.version < 3 ? ['Criteria', tipped('older version', `Filtered by version ${r.version}; version 3 is the current one`)] : null, source(r)])}
          <section><h4>Vacancy text</h4>${text(r, `<li><mark>${r.quote}</mark></li>`)}</section>`;
      },
    });
  }

  // ---------- Rated: the rows and the pane of Review ----------
  const BANDS = { green: 'Green', yellow: 'Yellow', red: 'Red', watch: 'Watch list' };
  const BAND_COUNTS = { green: 4, yellow: 8, red: 3, watch: 3 };
  const RATED_ALL = 15;
  const band = (score) => (score >= 80 ? 'green' : score >= 50 ? 'yellow' : 'red');
  const NEW = ['New', 'violet'];
  // The vacancies of Review with the scores, chips and facts they have there. `quotes`: the words a minus was found in.
  const RATED = [
    { role: 'Tech Lead Payments Platform (80–100%)', score: 88, company: 'Halden Pay AG', city: 'Zürich', posted: '13 Nov', rated: '14 Nov', now: NEW, source: 'jobs.ch',
      facts: [['Office', 'Hybrid, 2 days'], ['Language', 'English']], plus: ['Lead scope', 'Java, Spring, Kafka', 'Payments', 'Product company'], minus: [],
      summary: 'Leads six engineers on the card acquiring backend. Owns architecture of the settlement services, Java 21 and Kafka.' },
    { role: 'Tech Lead Payments Platform (80–100%)', score: 88, company: 'Halden Pay AG', city: 'Winterthur', posted: '12 Nov', rated: '13 Nov', now: ['Shortlisted', 'ok'], shortlisted: '14 Nov', source: 'jobs.ch',
      facts: [['Office', 'Hybrid, 2 days'], ['Language', 'English']], plus: ['Lead scope', 'Java, Spring, Kafka', 'Payments', 'Product company'], minus: [],
      summary: 'Leads six engineers on the card acquiring backend. Owns architecture of the settlement services, Java 21 and Kafka.' },
    { role: 'Senior Software Engineer Java, Card Payments Settlement Core', score: 82, company: 'Rotsee Mobility AG', city: 'Bern', posted: '12 Nov', rated: '13 Nov', now: NEW, source: 'jobs.ch',
      facts: [['Language', 'English, German a plus'], ['Office', '3 days']], plus: ['Lead scope', 'Java, Spring', 'Transport'], minus: [],
      summary: 'Technical owner of fare calculation and ticket validation for regional transport. Spring Boot services, PostgreSQL.' },
    { role: 'Senior Software Engineer (Java)', score: 64, company: 'Brunnmatt Systems AG', city: 'Bern', posted: '11 Nov', rated: '12 Nov', now: NEW, source: 'jobs.ch',
      facts: [['Language', 'English']], plus: ['Senior with ownership', 'Java, Spring, Kafka', 'Regulated systems'], minus: ['Company red flag'],
      flags: [OFFICE_MARK],
      redflag: { fact: 'Cut 60 engineering jobs after losing a public tender.', src: 'bern-news.example', date: 'Mar 2026' },
      summary: 'Backend for cantonal tax filing. Team of five, owns the integration with federal registers.' },
    { role: 'Senior Java Engineer, Client Data Platform for Life Insurers', score: 58, company: 'Ferrovia Assurances SA', city: 'Lausanne', posted: '10 Nov', rated: '11 Nov', now: NEW, source: 'jobs.ch',
      facts: [], plus: ['Java, Spring', 'Customer data'], minus: ['Commute'], quotes: { Commute: 'three days a week in our Lausanne office' },
      flags: [{ label: 'Language', title: 'Unclear: the text is in German or French and states no language requirement' }, OFFICE_MARK,
        AGENT_MARK('Mission may mean contracting'),
        { label: 'Applied here before', system: true, title: 'Set by the server: you applied to this company before. No minus' }],
      summary: 'Customer master data platform of an insurer. Senior IC role without architecture in the description.' },
    { role: 'Backend Engineer Java / Kotlin', score: 55, company: 'Nordhang Software GmbH', city: 'Basel', posted: '9 Nov', rated: '10 Nov', now: NEW, source: 'swissdevjobs',
      facts: [['Salary', 'CHF 120–135k'], ['Language', 'English']], plus: ['Java, Spring', 'Product company'], minus: ['Salary ceiling below target'],
      flags: [{ label: 'Applied here before', system: true, title: 'Set by the server: you applied to this company before. No minus' }],
      summary: 'Logistics planning product, small team. Kotlin in new services, Java in the core.' },
    { role: 'Lead Java Developer', score: 31, company: 'Kessler Consulting Partners', city: 'Zürich', posted: '6 Nov', rated: '7 Nov', now: ['Rejected: consulting', ''], source: 'jobs.ch',
      facts: [['Office', '3 days'], ['Language', 'English']], plus: ['Lead scope', 'Java, Spring'], minus: ['Consulting', '3 office days outside Bern'],
      quotes: { Consulting: 'placed at one of our banking clients', '3 office days outside Bern': 'on site in Zurich three days a week' },
      flags: [{ label: 'Filter quote not found', system: true, title: 'Set by the server: the quote of the filter was not found in the text, so the vacancy passed' }],
      summary: 'Placed at a bank client for 12 months, extension likely.' },
  ];
  const WATCHED = [
    { role: 'Senior Software Engineer, Infrastructure', score: 76, company: 'Quellwerk Labs', city: 'Zürich-Flughafen', unrec: true, posted: '12 Nov', rated: '13 Nov', now: NEW, source: 'LinkedIn',
      facts: [], plus: ['Infrastructure', 'Senior IC'], minus: ['Algorithmic rounds'] },
    { role: 'Staff Engineer, Payments Ledger', score: 71, company: 'Quellbach Fintech AG', city: 'Zürich', posted: '14 Nov', rated: '15 Nov', now: NEW, source: 'jobs.ch',
      facts: [['Office', 'Hybrid, 3 days'], ['Language', 'English']], plus: ['Staff scope', 'Java, Spring, Kafka'], minus: ['Office 3 days'] },
    { role: 'Principal Engineer, Data Platform', score: 47, company: 'Glarus Data AG', city: 'Cham', posted: '8 Nov', rated: '9 Nov', now: NEW, source: 'jobs.ch',
      facts: [], plus: ['Data platform'], minus: ['Office 4 days', 'Salary ceiling below target'] },
  ];
  // Company briefs as Review has them (companies.brief.short).
  const BRIEFS = {
    'Halden Pay AG': ['Card acquirer for Swiss merchants, owned by two cantonal banks. Profitable, hiring in engineering.', [['Size', '350 people'], ['Reviews', '4.1 of 5, 86 on kununu'], ['Interviews', 'practical']]],
    'Rotsee Mobility AG': ['Ticketing and fare software for regional transport operators.', [['Size', '120 people'], ['Reviews', 'not checked'], ['Interviews', 'unknown']]],
    'Brunnmatt Systems AG': ['Software vendor for cantonal administrations: tax, registers, e-government.', [['Size', '900 people'], ['Reviews', '3.4 of 5, 212 on kununu'], ['Interviews', 'practical']]],
    'Quellwerk Labs': ['Cloud infrastructure start-up, series B in 2025. Builds a managed platform for event streaming.', [['Size', '140 people'], ['Reviews', '4.3 of 5, 31 on kununu'], ['Interviews', 'algorithmic and system design']]],
    'Glarus Data AG': ['Data warehouse and reporting for Swiss insurers and pension funds.', [['Size', '260 people'], ['Reviews', 'not checked'], ['Interviews', 'unknown']]],
    'Quellbach Fintech AG': ['Core ledger for private banks, owned by its founders. Profitable since 2022.', [['Size', '210 people'], ['Reviews', '3.9 of 5, 54 on kununu'], ['Interviews', 'practical']]],
  };
  // What the score is summed from, and when it was given.
  const scoreTip = (r) => `${Lean.weighted(r)} · rated ${r.rated}${r.now[0] === 'Shortlisted' ? `, shortlisted ${r.shortlisted}` : ''}`;
  // The pane of Review: actions, why with the score in the heading, facts, company, text.
  function ratedPane(r) {
    const chips = '<div class="chips">' + r.plus.map((t) => Lean.chip(t, 'p')).join('') +
      r.minus.map((t) => Lean.chip(t, 'm', t === 'Company red flag' && r.redflag ? `${r.redflag.fact} (${r.redflag.src}, ${r.redflag.date})` : undefined)).join('') + '</div>';
    const red = r.redflag ? `<div class="redflag" role="note" aria-label="Company red flag"><span class="ico">${RED_FLAG}</span><div>${r.redflag.fact}<br><span class="src"><a href="#">${r.redflag.src}</a>, ${r.redflag.date}</span></div></div>` : '';
    const brief = BRIEFS[r.company];
    const where = r.unrec ? ['Location', App.placeFact({ raw: r.city })] : place(r);
    const quoted = Object.entries(r.quotes ?? {}).map(([name, words]) => `<li>We expect <mark class="mq" tabindex="0" data-tip="${q(name)}">${words}</mark></li>`).join('');
    return `${head(r)}
      <div class="actions">${btn('Open', '', 'o')}</div>
      <section><h4 class="why-head">Why ${BANDS[band(r.score)]}<span class="sr-only">, score</span> <span class="rank sm ${band(r.score)}" tabindex="0" data-tip="${scoreTip(r)}">${r.score}</span></h4>${chips}${marks(r)}${red}</section>
      ${facts([['Posted', r.posted], where, ...r.facts, source(r)])}
      <section><h4>Company</h4><div class="company-card">${brief ? Lean.brief(brief, !!r.redflag)
        : '<p class="none">No brief yet. The agent writes one when it rates a vacancy that can reach a better group.</p>'}</div></section>
      <section><h4>Vacancy text</h4>${text(r, quoted)}</section>`;
  }
  function ratedView(key) {
    const of = key === 'watch' ? WATCHED : key ? RATED.filter((r) => band(r.score) === key) : RATED;
    const fresh = (r) => r.now === NEW;
    const rows = of.filter((r) => picked.rated === 0 || (picked.rated === 1) === fresh(r));
    const total = key ? BAND_COUNTS[key] : RATED_ALL;
    // Of the 15 rated, 5 are new in Review; a band splits what its rows show.
    const still = key ? of.filter(fresh).length : 5;
    sheetView({
      title: key ? BANDS[key] : 'Rated',
      label: 'Selected vacancy',
      toolbar: `${segs('rated', [['All', total], ['Still new', still], ['Decided', total - still]], picked.rated)}${App.search('Search role or company')}</div>`,
      // The score stands where Review has it; its bubble opens on hover and tap here, and from the keyboard in the pane.
      // "New" is what a rated vacancy is until you decide: only a decision stands on the row.
      body: table(rows.map((r) => row(r, `<span class="rank ${band(r.score)}" data-tip="${scoreTip(r)}">${r.score}</span>`, fresh(r) ? '' : App.pill(...r.now), r.posted)).join('')),
      foot: `${rows.length} of ${[total, still, total - still][picked.rated]}, highest score first`,
      pane: (i) => ratedPane(rows[i]),
    });
  }

  // ---------- To evaluate ----------
  // Both vacancies that wait were given up by a built-in run; `skipped` is the server's reason.
  const WAITING = [
    { role: 'Principal Engineer Payments', company: 'Halden Pay AG', city: 'Zürich', source: 'jobs.ch', step: 'Rating', date: '18 Nov',
      skipped: 'the model named a rule that is not in your criteria.' },
    { role: 'Backend Engineer Kotlin', company: 'Nordhang Software GmbH', city: 'Basel', source: 'swissdevjobs', step: 'Filter', date: '18 Nov',
      skipped: 'the model gave the title "Kotlin Engineer", which is not the title of the posting.' },
  ];
  let skippedLeft = true;
  const stepPill = (step) => App.pill(step, step === 'Rating' ? 'violet' : '');
  function waitingView() {
    const rows = WAITING.filter((r) => picked.waiting === 0 || r.step === ['', 'Filter', 'Rating'][picked.waiting]);
    const n = (step) => WAITING.filter((r) => r.step === step).length;
    sheetView({
      title: 'To evaluate',
      label: 'Selected vacancy',
      toolbar: `${segs('waiting', [['All', WAITING.length], ['Filter', n('Filter')], ['Rating', n('Rating')]], picked.waiting)}</div>`,
      top: skippedLeft ? notice('info', 'Skipped', `${WAITING.length} vacancies were skipped by the built-in evaluation.`, btn('Evaluate again', 'data-again="skipped"')) : '',
      body: table(rows.map((r) => row(r, App.avatar(r.company), stepPill(r.step) + (skippedLeft ? App.pill('Skipped', 'warn') : ''), r.date)).join('')),
      foot: `${rows.length} of ${WAITING.length}, newest first`,
      pane: (i) => {
        const r = rows[i];
        return `${head(r)}
          <div class="actions">${btn('Open', '', 'o')}</div>
          ${skippedLeft ? `<section>${notice('info', 'Skipped', `Skipped: ${q(r.skipped)}`, btn('Evaluate again', 'data-again="one"'))}</section>` : ''}
          ${facts([['Posted', r.date], place(r), source(r)])}
          <section><h4>Vacancy text</h4><div class="text start"><p>${r.company} is looking for a ${r.role} in ${r.city}. You build and run the backend services of our platform together with a small product team, from design to operation…</p></div></section>`;
      },
    });
  }

  // ---------- Runs ----------
  // Two kinds: a step of the agent (it took batches over MCP) and a run of the built-in evaluation (the server
  // called the model with the user's key, all steps in one run).
  const SMALL = 'claude-haiku-5-5', LARGE = 'claude-sonnet-5-5';
  const RUNS = [
    { day: 'Today', st: 'fail', at: '10:30', builtIn: true, took: '1 s', why: 'model_unavailable', choice: 'Automatic · Balanced', models: null,
      steps: { filter: [0, 0, 0], places: 0, rating: [0, 0, 0], briefs: [0, 0], translated: 0 }, skipped: [], usage: [], cost: 0 },
    { day: 'Today', st: 'fail', at: '09:40', builtIn: true, took: '1 min', why: 'key_rejected', choice: 'Automatic · Balanced',
      steps: { filter: [3, 0, 0], places: 0, rating: [0, 0, 0], briefs: [0, 0], translated: 0 }, skipped: [],
      usage: [[SMALL, 4210, 0, 0, 0, 0, 0.0004]], cost: 0.0004 },
    { day: 'Today', st: 'ok', at: '09:12', builtIn: true, took: '6 min', why: 'done', choice: 'Automatic · Balanced', instead: LARGE, models: [SMALL, 'claude-sonnet-5'],
      steps: { filter: [12, 7, 5], places: 2, rating: [7, 6, 1], briefs: [2, 0], translated: 6 }, skipped: [],
      usage: [[SMALL, 61840, 4120, 9800, 41200, 0, 0.0136], ['claude-sonnet-5', 88400, 9310, 12400, 52000, 3, 0.3606]], cost: 0.3742 },
    { day: 'Yesterday', st: 'ok', at: '20:05', builtIn: true, took: '14 min', why: 'limit_cost', mark: 'limit', choice: 'Manual',
      steps: { filter: [40, 22, 18], places: 4, rating: [22, 19, 3], briefs: [9, 1], translated: 19 }, skipped: [],
      usage: [[SMALL, 214300, 15900, 9800, 198000, 0, 0.0476], [LARGE, 402100, 51200, 12400, 380000, 27, 1.9591]], cost: 2.0067 },
    { day: 'Yesterday', st: 'ok', at: '19:30', builtIn: true, took: '3 min', why: 'stopped', mark: 'stopped', choice: 'Automatic · Balanced',
      steps: { filter: [7, 5, 1], places: 0, rating: [5, 4, 0], briefs: [0, 0], translated: 3 },
      skipped: WAITING.map((r) => [r.role, r.company, r.step, r.skipped]),
      usage: [[SMALL, 30200, 2100, 9800, 18000, 0, 0.0064], [LARGE, 35800, 4020, 12400, 16000, 0, 0.1474]], cost: 0.1538 },
    { day: 'Yesterday', st: 'ok', at: '18:34', stage: 'Rating', taken: 8, done: 8, took: '11 min' },
    { day: 'Yesterday', st: 'ok', at: '18:32', stage: 'Filter', taken: 12, done: 12, took: '2 min' },
    { day: 'Yesterday', st: 'warn', at: '06:10', stage: 'Rating', taken: 9, done: 6, took: '34 min',
      problem: 'A batch of 3 was not returned in 30 minutes; its vacancies wait for evaluation again.' },
    { day: 'Yesterday', st: 'ok', at: '06:07', stage: 'Filter', taken: 23, done: 23, took: '3 min' },
    { day: '13 Nov', st: 'ok', at: '19:02', stage: 'Rating', taken: 5, done: 5, took: '8 min' },
    { day: '13 Nov', st: 'ok', at: '19:00', stage: 'Filter', taken: 10, done: 10, took: '2 min' },
  ];
  // A failed run in the words of its line in Needs attention of Digest, the code last; the button is named after the fix.
  const FAILED = {
    model_unavailable: ['Evaluation stopped: your API key cannot use any supported model.', 'Choose model', 'Stopped: no supported model'],
    key_rejected: ['Evaluation stopped: Anthropic rejected the API key (401 authentication_error).', 'Replace key', 'Stopped: API key rejected'],
  };
  const MARK = { limit: 'Limit', stopped: 'Stopped' };
  // What a step of the agent did, in the word of its step.
  const agentDid = (r) => `${r.done < r.taken ? `${r.done} of ${r.taken}` : r.done} ${r.stage === 'Filter' ? 'filtered' : 'rated'}`;
  // A run that ended as planned says nothing about its end.
  const ENDED = { limit_cost: 'Money limit of $2.00 reached; 6 vacancies were left', stopped: 'Stopped by you' };
  const money = (x) => x < 0.01 ? '<$0.01' : '$' + x.toFixed(2);
  const tok = (n) => !n ? '' : n >= 1000 ? (n / 1000).toFixed(n >= 100000 ? 0 : 1) + 'k' : String(n);
  const evaluated = (r) => r.steps.filter[0] || r.steps.rating[0];
  // While a run goes (?eval=running or stopping) its row is on top and Stop is in its pane.
  function liveRun() {
    const state = App.evalState();
    if (state !== 'running' && state !== 'stopping') return null;
    return { day: 'Today', st: 'run', at: '10:02', builtIn: true, took: state === 'stopping' ? 'stopping…' : 'running', live: state, choice: 'Automatic · Balanced',
      steps: { filter: [24, 14, 10], places: 1, rating: [8, 8, 0], briefs: [1, 0], translated: 4 }, skipped: [],
      usage: [[SMALL, 52100, 3900, 9800, 30000, 0, 0.0118], [LARGE, 61000, 6200, 12400, 30000, 3, 0.2982]], cost: 0.31 };
  }
  function runLine(r) {
    if (!r.builtIn) return `<b>${r.at}, Agent</b><span class="sub">${agentDid(r)}</span>`;
    return `<b>${r.at}, Built-in</b><span class="sub">${FAILED[r.why]?.[2] ?? `${evaluated(r)} evaluated · ${money(r.cost)}`}</span>`;
  }
  let runAt = 0;
  function runsView(keep) {
    const live = liveRun();
    const all = [...(live ? [live] : []), ...RUNS];
    const rows = all.filter((r) => picked.runs === 0 || (picked.runs === 1) === !r.builtIn);
    let day = '', n = 0;
    // The status icon of a row is no Tab stop of its own: the row says it to a screen reader, the pane to the eye.
    const icon = (r) => App.st(r.st).replace(' tabindex="0"', '');
    const body = rows.map((r) => {
      const open = r.day !== day ? `${day ? '</ol></div>' : ''}<p class="daylabel" id="day-${++n}" role="presentation">${r.day}</p><div class="table" role="group" aria-labelledby="day-${n}"><ol role="none">` : '';
      day = r.day;
      return open + `<li class="row" role="option" aria-selected="false" tabindex="-1"><div class="runrow">${icon(r)}<span>${runLine(r)}</span>
        <span class="date">${r.mark ? App.pill(MARK[r.mark], r.mark === 'limit' ? 'warn' : '') + ' ' : ''}${r.took}</span></div></li>`;
    }).join('') + '</ol></div>';
    sheetView({
      title: 'Runs',
      label: 'Selected run',
      toolbar: `${segs('runs', [['All', all.length], ['Agent', all.filter((r) => !r.builtIn).length], ['Built-in', all.filter((r) => r.builtIn).length]], picked.runs)}</div>`,
      body: rows.length ? body : '',
      start: keep ? runAt : 0,
      picked: (i) => { runAt = i; },
      pane: (i) => rows[i].builtIn ? builtInPane(rows[i]) : agentPane(rows[i]),
    });
  }
  const runHead = (r, pill = '') => `<div class="screen-head"><div><h2>${r.day} ${r.at}</h2></div>${pill}</div>`;
  function agentPane(r) {
    return `${runHead(r)}
      ${r.problem ? `<section>${notice('warn', 'Finished with a problem', r.problem)}</section>` : ''}
      <section>${App.kv([['By', 'Agent'], ['Step', stepPill(r.stage)], ['Vacancies', agentDid(r)], ['Duration', r.took]])}</section>`;
  }
  const USAGE = [['Model', (u) => `<span class="model">${u[0]}</span>`, ''], ['Input', (u) => tok(u[1]), 'num'], ['Output', (u) => tok(u[2]), 'num'],
    ['Cache write', (u) => tok(u[3]), 'num'], ['Cache read', (u) => tok(u[4]), 'num'], ['Searches', (u) => u[5] || '', 'num'], ['Cost', (u) => money(u[6]), 'num']];
  const usageTable = (rows) => `<div class="dt-wrap"><table class="dt usage"><thead><tr>${USAGE.map(([h, , cls]) => `<th class="${cls}">${h}</th>`).join('')}</tr></thead>
    <tbody>${rows.map((u) => `<tr>${USAGE.map(([h, cell, cls]) => `<td class="${cls}" data-h="${h}">${cell(u)}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
  function modelsLine(r) {
    if (r.models === null) return r.choice;
    const [small, large] = r.models ?? [SMALL, LARGE];
    // A model id is a name, not code: it keeps the font of the text.
    const code = (name, does) => `<span class="model-id" tabindex="0" data-tip="${does}">${name}</span>`;
    return `${r.choice}<br>${code(small, 'The filter, places and translation')} ${code(large, 'The rating and company briefs')}` +
      (r.instead ? `<span class="instead">${r.instead} is not available to this key</span>` : '');
  }
  function builtInPane(r) {
    const s = r.steps, failed = FAILED[r.why];
    const stop = r.live ? `<div class="actions"><button class="btn" type="button" data-stoprun ${r.live === 'stopping' ? 'disabled' : 'data-tip="The call under way is finished and kept"'}>Stop</button></div>` : '';
    const problem = failed ? `<section>${notice('fail', 'Failed', failed[0], `<a class="btn" href="${to('settings', 'ai')}">${failed[1]}</a>`)}</section>` : '';
    // Only the steps that took something speak; a batch that was not judged went back.
    const judged = (list, a, b) => list[1] + list[2] ? `${list[0]} taken: ${[list[1] && `${list[1]} ${a}`, list[2] && `${list[2]} ${b}`].filter(Boolean).join(', ')}` : `${list[0]} taken, back in the queue`;
    const steps = [
      s.filter[0] && ['Filter', judged(s.filter, 'passed', 'filtered')],
      s.places && ['Places', `${s.places} ${s.places === 1 ? 'place' : 'places'} recognised`],
      s.rating[0] && ['Rating', judged(s.rating, 'rated', 'rejected by a red flag')],
      s.briefs[0] && ['Company briefs', `${s.briefs[0]} written${s.briefs[1] ? `, ${s.briefs[1]} skipped` : ''}`],
      s.translated && ['Translated', s.translated],
    ].filter(Boolean);
    const total = `${money(r.cost)}${r.live ? ' of $2.00' : ''}`;
    const skipped = r.skipped.length ? `<section><h4>Skipped<small>${r.skipped.length}</small> ${App.st('info', 'The agent evaluates them; the built-in evaluation tries again after 7 days, with new criteria or after Evaluate again')}</h4>
      <ul class="refused">${r.skipped.map(([role, company, step, why]) => `<li><a href="#">${role}</a>, ${company} · ${step}<span>${why[0].toUpperCase() + why.slice(1)}</span></li>`).join('')}</ul></section>` : '';
    return `${runHead(r, r.live ? App.pill(r.live === 'stopping' ? 'Stopping…' : 'Running', 'violet') : '')}
      ${stop}${problem}
      <section>${App.kv([['By', 'Built-in evaluation, Anthropic'], ['Models', modelsLine(r)], ...(ENDED[r.why] ? [['Ended', ENDED[r.why]]] : []), ...(r.live ? [] : [['Duration', r.took]])])}</section>
      ${steps.length ? `<section><h4>Vacancies</h4>${App.kv(steps)}</section>` : ''}
      ${r.usage.length ? `<section><h4>Tokens and cost<small tabindex="0" data-tip="At the prices of 5 Dec; the bill is in the Anthropic console">total ${total}</small></h4>
        <details class="brief-more"><summary>More${CHEVRON}</summary>${usageTable(r.usage)}</details></section>` : ''}
      ${skipped}`;
  }

  // ---------- The side panel: the views, the phone menu, the hint ----------
  // Under 900px, as Review: the three lists as tiles in one row, everything else of the side panel (the rules, the
  // bands, Runs) behind one more button with a menu, which shows the name of the list picked from it.
  const VIEWS = [
    { id: 'filtered', name: 'Filtered', n: FILTERED_ALL, group: 'Rule', subs: CRITERIA.map((id) => ({ id, name: RULES[id][0], n: COUNTS[id] })) },
    { id: 'rated', name: 'Rated', n: RATED_ALL, group: 'Band', subs: Object.keys(BANDS).map((id) => ({ id, name: BANDS[id], n: BAND_COUNTS[id], dot: id })) },
    { id: 'waiting', name: 'To evaluate', n: WAITING.length, subs: [] },
    { id: 'runs', name: 'Runs', subs: [] },
  ];
  const MENU = [
    { label: 'Filtered by rule', items: VIEWS[0].subs },
    { label: 'Rated by band', items: VIEWS[1].subs },
    { label: 'History', items: [{ id: 'runs', name: 'Runs' }] },
  ];
  function phoneNav(el, id) {
    const n = (x) => x.n ? `<span class="n">${x.n}</span>` : '';
    const dot = (x) => x.dot ? `<span class="dot ${x.dot}" aria-hidden="true"></span>` : '';
    const picked = MENU.flatMap((g) => g.items).find((x) => x.id === id);
    el.innerHTML = `<nav class="evtiles" aria-label="Lists">${VIEWS.slice(0, 3).map((v) => `<button type="button" class="evtile" data-go="${v.id}" ${v.id === id ? 'aria-current="true"' : ''}>${v.name}${n(v)}</button>`).join('')}
        <button type="button" class="evtile evmore ${picked ? 'is-picked' : ''}" aria-haspopup="menu" popovertarget="evmenu" ${picked ? 'aria-current="true"' : ''}>${picked ? `${dot(picked)}${picked.name}${n(picked)}` : '<span aria-hidden="true">···</span><span class="sr-only">Other lists</span>'}${CHEVRON}</button>
        <div class="evmenu" id="evmenu" role="menu" aria-label="Other lists" popover>${MENU.map((g) => `<p class="evmenu-label" role="presentation">${g.label}</p>${g.items.map((x) => `<button type="button" role="menuitemradio" aria-checked="${x.id === id}" tabindex="-1" data-go="${x.id}">${dot(x)}<span class="name">${x.name}</span>${n(x)}</button>`).join('')}`).join('')}</div></nav>`;
    const btn = el.querySelector('.evmore'), menu = el.querySelector('.evmenu');
    const items = () => [...menu.querySelectorAll('[role=menuitemradio]')];
    // The menu is a native popover, placed under its button when it opens, kept 8px inside the window.
    menu.addEventListener('toggle', (e) => {
      btn.setAttribute('aria-expanded', String(e.newState === 'open'));
      if (e.newState !== 'open') return;
      const r = btn.getBoundingClientRect();
      menu.style.top = `${r.bottom + 4}px`;
      menu.style.left = `${Math.max(8, Math.min(r.left, innerWidth - menu.offsetWidth - 8))}px`;
      (items().find((b) => b.getAttribute('aria-checked') === 'true') ?? items()[0]).focus();
    });
    menu.addEventListener('keydown', (e) => {
      const list = items(), at = list.indexOf(document.activeElement);
      if (e.key === 'ArrowDown') list[(at + 1) % list.length].focus();
      else if (e.key === 'ArrowUp') list[(at - 1 + list.length) % list.length].focus();
      else return;
      e.preventDefault();
    });
  }
  let shown = 'filtered';
  function show(id, keep) {
    shown = id;
    if (id === 'filtered') filteredView();
    else if (CRITERIA.includes(id)) filteredView(id);
    else if (id === 'rated') ratedView();
    else if (id in BANDS) ratedView(id);
    else if (id === 'waiting') waitingView();
    else runsView(keep);
  }
  // The stage hint folded to its title, as on Review: the two ways to start, in the words of the glossary.
  function hint() {
    const card = document.querySelector('.side .card.collect');
    card.classList.add('stage-hint');
    card.innerHTML = `<h2><button type="button" class="hint-toggle" aria-expanded="false" aria-controls="stage-hint-text">How it works${CHEVRON}</button></h2>
      <p class="hint" id="stage-hint-text" style="margin:8px 0 0" hidden>The agent: run <code class="mono">/jobs evaluate</code> in Claude Code. Built-in evaluation: press play on Evaluate above; the server uses your API key from <a href="settings.html#ai">Settings → AI</a>.</p>`;
    const toggle = card.querySelector('.hint-toggle');
    toggle.addEventListener('click', () => {
      const open = toggle.getAttribute('aria-expanded') !== 'true';
      toggle.setAttribute('aria-expanded', String(open));
      card.querySelector('#stage-hint-text').hidden = !open;
    });
  }

  function init() {
    sheet = document.getElementById('sheet');
    hint();
    document.addEventListener('keydown', keydown);
    sheet.addEventListener('click', (e) => {
      const keys = e.target.closest('[data-keys]');
      if (keys) return setKeys(keys.dataset.keys === 'show', true);
      const seg = e.target.closest('[data-seg] .seg button');
      if (seg) {
        const id = seg.closest('[data-seg]').dataset.seg, at = [...seg.parentElement.children].indexOf(seg);
        picked[id] = at;
        show(shown);
        return sheet.querySelectorAll('[data-seg] .seg button')[at].focus();
      }
      if (e.target.closest('[data-stoprun]')) return App.stopEvaluate();
      if (e.target.closest('[data-attn-run]')) return document.querySelector('#strip [data-run="evaluate"]')?.click();
      const again = e.target.closest('[data-again]');
      if (!again) return;
      if (again.dataset.again === 'one') return App.toast('It waits for evaluation again.');
      skippedLeft = false;
      show(shown);
      App.toast('The next built-in run takes them again.');
    });
    document.addEventListener('evalchange', () => { if (shown === 'runs') show('runs', true); });

    // Digest sends "Evaluate again" of the skipped vacancies here: they are the ones that wait.
    if (location.hash === '#skipped') history.replaceState(null, '', '#waiting');
    const evnav = document.getElementById('evnav');
    let go = () => {};
    evnav.addEventListener('click', (e) => {
      const b = e.target.closest('[data-go]');
      if (!b) return;
      const fromMenu = !!b.closest('.evmenu');
      evnav.querySelector('.evmenu')?.hidePopover();
      go(b.dataset.go);
      (fromMenu ? evnav.querySelector('.evmore') : evnav.querySelector(`.evtile[data-go="${b.dataset.go}"]`))?.focus();
    });
    // A rule that filtered nothing shows no count.
    const sub = (id, name, n) => ({ id, name, n: n || undefined, sub: true });
    go = App.sideNav(document.getElementById('nav'), [
      { id: 'filtered', name: 'Filtered', n: FILTERED_ALL },
      ...CRITERIA.map((id) => sub(id, RULES[id][0], COUNTS[id])),
      { id: 'rated', name: 'Rated', n: RATED_ALL },
      ...Object.keys(BANDS).map((id) => sub(id, BANDS[id], BAND_COUNTS[id])),
      { id: 'waiting', name: 'To evaluate', n: WAITING.length },
      { label: 'History' },
      { id: 'runs', name: 'Runs' },
    ], (it) => { phoneNav(evnav, it.id); show(it.id); });
  }

  return { init };
})();
