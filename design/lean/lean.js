// The switch between the screen as it is on the stand ("now") and the proposal ("new").
// ?v=now or ?v=new wins and is remembered; the proposal is the default.
(() => {
  const q = new URLSearchParams(location.search);
  let stored = null;
  try { stored = localStorage.getItem('mock-v'); } catch { /* a file:// page may refuse */ }
  const v = q.get('v') ?? stored ?? 'new';
  try { localStorage.setItem('mock-v', v); } catch { /* same */ }
  window.LEAN = v === 'new';

  // The rule texts as the criteria of the stand carry them; invented wording.
  const FULL = {
    'Lead scope': 'Role scope: Lead, Staff or Principal, or Senior with architecture or ownership in the description',
    'Senior with ownership': 'Role scope: Lead, Staff or Principal, or Senior with architecture or ownership in the description',
    'Senior IC': 'Role scope: Lead, Staff or Principal, or Senior with architecture or ownership in the description',
    'Java, Spring, Kafka': 'Stack: Java is the required main backend language (not one of several alternatives)',
    'Java, Spring': 'Stack: Java is the required main backend language (not one of several alternatives)',
    'Payments': 'Domain: payments, regulated systems, customer data, transport',
    'Regulated systems': 'Domain: payments, regulated systems, customer data, transport',
    'Customer data': 'Domain: payments, regulated systems, customer data, transport',
    'Transport': 'Domain: payments, regulated systems, customer data, transport',
    'Product company': 'Company type: a product company with its own engineering, not a body lease',
    'Company red flag': 'Company: a red flag in the news of the last 12 months',
    'Commute': 'Commute: more than 60 minutes door to door',
    'Salary ceiling below target': 'Salary: the stated ceiling is below the target',
  };
  // Rules of chips the stand shows only in the other lists; the proposal alone needs their text for the bubble.
  const FULL_LEAN = {
    ...FULL,
    'Staff scope': FULL['Lead scope'],
    'Infrastructure': 'Domain: infrastructure and platforms',
    'Data platform': 'Domain: data platforms',
    'Algorithmic rounds': 'Interviews: algorithmic rounds instead of practical tasks',
    'Office 3 days': 'Office: more than two days a week in the office',
    'Office 4 days': 'Office: more than two days a week in the office',
    '4 office days': 'Office: more than two days a week in the office',
    '3 office days outside Bern': 'Office: more than two days a week in the office',
    'Consulting': 'Company type: a product company with its own engineering, not a body lease',
  };
  // What each found thing adds to the score or takes from it; invented, like the rules. A vacancy that passed the
  // hard rules starts from BASE.
  const BASE = 40;
  const WEIGHT = {
    'Lead scope': 16, 'Staff scope': 18, 'Senior with ownership': 12, 'Senior IC': 14,
    'Java, Spring, Kafka': 16, 'Java, Spring': 14,
    'Payments': 10, 'Regulated systems': 12, 'Customer data': 12, 'Transport': 12, 'Infrastructure': 26, 'Data platform': 20,
    'Product company': 6,
    'Company red flag': -16, 'Commute': -8, 'Salary ceiling below target': -5, 'Algorithmic rounds': -4,
    'Office 3 days': -3, 'Office 4 days': -8, '4 office days': -5, '3 office days outside Bern': -9, 'Consulting': -30,
  };
  const esc = (t) => t.replace(/"/g, '&quot;');
  // Dates of the brief in the one format of the screen: 2026-11 reads Nov 2026.
  const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const months = (t) => t.replace(/\b(\d{4})-(\d{2})\b/g, (m, y, mm) => `${MONTHS[mm - 1]} ${y}`);

  window.Lean = {
    // Now: the whole rule in the chip. Proposed: its short name, the whole rule on hover and focus.
    // `fact` replaces the rule in the bubble where the chip stands for one fact (the company red flag).
    chip(t, cls, fact) {
      if (!window.LEAN) return `<span class="chip ${cls}">${FULL[t] ?? t}</span>`;
      return `<span class="chip ${cls}" tabindex="0" data-tip="${esc(fact ?? FULL_LEAN[t] ?? t)}">${t}</span>`;
    },
    // The bubble of a score: what it is summed from.
    weighted(r) {
      const part = (t) => `${t} ${WEIGHT[t] < 0 ? '−' : '+'}${Math.abs(WEIGHT[t])}`;
      return esc(`Base ${BASE} · ${[...r.plus, ...r.minus].map(part).join(' · ')} = ${r.score}`);
    },
    // Now: the six points of the brief. Proposed: one sentence, three facts, the rest behind "Full brief".
    brief([text, facts], flagged = false) {
      const get = (k) => facts.find(([key]) => key === k)?.[1] ?? 'unknown';
      const points = [
        `Business: ${text}`,
        `Size: about ${get('Size')} (company site, 2026-11); a second office opened in 2026-01.`,
        'Results: revenue grew in 2025 after a loss in 2024; no figures published (annual report 2025).',
        'Layoffs, losses, restructuring in last 12 months: not found (search 2026-11).',
        `Employer rating: ${get('Reviews')} (2026-11).`,
        `Interview style: ${get('Interviews')}.`,
      ];
      const list = (items) => `<ul class="brief-points">${items.map((p) => `<li>${p}</li>`).join('')}</ul>`;
      if (!window.LEAN) return list(points);
      // One sentence; behind the disclosure only what it, the facts and the red flag above do not say.
      const [first, ...rest] = text.split(/(?<=\.)\s+/);
      const more = [...rest, 'A second office opened in 2026-01 (company site, 2026-11).', points[2], ...(flagged ? [] : [points[3]])].map(months);
      // A fact nobody checked is not printed.
      const known = facts.filter(([, v]) => v !== 'unknown' && v !== 'not checked');
      return `<p>${first}</p>${known.length ? `<dl>${known.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl>` : ''}
        <details class="brief-more"><summary>More on the company<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4"/></svg></summary>${list(more)}</details>`;
    },
  };

  // One bubble for every [data-tip] of the proposal: on hover, focus and tap, kept 8px inside the window.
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

  document.addEventListener('DOMContentLoaded', () => {
    if (window.LEAN) bubbles();
    document.body.classList.toggle('lean', window.LEAN);
    const to = (page, ver) => { const p = new URLSearchParams(location.search); p.set('v', ver); return `${page}?${p}${location.hash}`; };
    const here = location.pathname.split('/').pop() || 'digest.html';
    const bar = document.createElement('div');
    bar.className = 'mock-switch';
    bar.innerHTML = `<button type="button" aria-label="Mockup switch">⋮</button><a href="${to(here, 'now')}" ${window.LEAN ? '' : 'aria-current="true"'}>Now</a>
      <a href="${to(here, 'new')}" ${window.LEAN ? 'aria-current="true"' : ''}>Proposed</a>
      <span class="gap"></span>
      ${[['digest','Digest',''],['collect','Collect',''],['evaluate','Evaluate',''],['review','Review','#b'],['prepare','Prepare',''],['applied','Applied',''],['settings','Settings',''],['onboarding','Onboarding',''],['pipeline','Pipeline','']].map(([f, n, h]) => `<a href="${f}.html?v=${v}${h}" ${here === f + '.html' ? 'aria-current="page"' : ''}>${n}</a>`).join('')}`;
    // The switch folds into a small tab at the left edge, so it never covers a save bar; on a phone it starts folded.
    const fold = (on) => { bar.classList.toggle('folded', on); sessionStorage.setItem('mock-switch', on ? '1' : '0'); };
    const kept = sessionStorage.getItem('mock-switch');
    bar.classList.toggle('folded', kept ? kept === '1' : innerWidth < 900);
    bar.querySelector('button').addEventListener('click', () => fold(!bar.classList.contains('folded')));
    document.body.append(bar);
    // Links of the mockup keep the chosen version.
    document.querySelectorAll('a[href$=".html"], a[href*=".html#"]').forEach((a) => {
      const [path, hash] = a.getAttribute('href').split('#');
      if (!path.includes('?')) a.setAttribute('href', `${path}?v=${v}${hash ? '#' + hash : ''}`);
    });
  });
})();
