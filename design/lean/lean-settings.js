// Settings: helpers of the proposal (?v=new). The page calls them only while window.LEAN is set.
(() => {
  const esc = (s) => String(s ?? '').replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
  const CHEV = '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4"/></svg>';
  const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

  // What both texts share at their start and end stays plain, the middle is marked as taken out and put in; a long
  // shared part keeps a few words next to the change and an ellipsis for the rest, so a change of a long rule reads
  // as the change alone.
  function hunks(before, after, keep = 4) {
    const cut = (t) => String(t).split(/(\s+|[,.;:])/).filter((x) => x !== '');
    const a = cut(before), b = cut(after);
    let start = 0;
    while (start < a.length && start < b.length && a[start] === b[start]) start++;
    let end = 0;
    while (end < a.length - start && end < b.length - start && a[a.length - 1 - end] === b[b.length - 1 - end]) end++;
    const head = a.slice(0, start).join(''), tail = end ? a.slice(a.length - end).join('') : '';
    const gone = a.slice(start, a.length - end).join(''), come = b.slice(start, b.length - end).join('');
    const words = (t) => t.trim().split(/\s+/).filter(Boolean);
    const lead = words(head).length > keep ? `… ${words(head).slice(-keep).join(' ')}${/\s$/.test(head) ? ' ' : ''}` : head;
    const rest = words(tail).length > keep ? `${/^\s/.test(tail) ? ' ' : ''}${words(tail).slice(0, keep).join(' ')} …` : tail;
    return `${esc(lead)}${gone ? `<del>${esc(gone)}</del>` : ''}${come ? `<ins>${esc(come)}</ins>` : ''}${esc(rest)}`;
  }

  const side = document.querySelector('.side');
  const nav = document.getElementById('nav');
  let hintBox = null, pick = null, waits = null;

  window.LS = {
    hunks,
    // The bubble of lean.js on an element; `reach` makes a plain element focusable so the keyboard opens it too.
    tip: (text, reach = false) => ` data-tip="${esc(text)}"${reach ? ' tabindex="0"' : ''}`,
    // One date format: "19 Nov 12:56", "5 Dec".
    date(t) {
      const dots = /^(\d{2})\.(\d{2})\.\d{4}(?:, (\d{2}:\d{2}))?$/.exec(t);
      if (dots) return `${+dots[1]} ${MONTHS[dots[2] - 1]}${dots[3] ? ' ' + dots[3] : ''}`;
      return String(t).replace(/ \d{4}\b/, '').replace(',', '');
    },
    // The first sentence of a generated text and the rest of it.
    sentence(text) { const [first, ...rest] = String(text).split(/(?<=[.!?])\s+/); return [first, rest.join(' ')]; },
    // What the sentence and the facts do not say, behind the disclosure of the company brief.
    more: (html, label = 'More') => (html.trim() ? `<details class="brief-more"><summary>${label}${CHEV}</summary><div class="more-body">${html}</div></details>` : ''),
    // A note of the mockup itself: marked as such, closed, and not part of the text of the screen.
    mock: (html) => `<details class="mock-note" data-mock><summary>Mockup note${CHEV}</summary><div>${html}</div></details>`,
    // The save bar of Criteria for a form of another part: hidden while the draft is as saved.
    savebar({ changes, busy = false, form, discard, label = 'Save' }) {
      if (!changes && !busy) return '';
      return `<div class="savebar" role="region" aria-label="Unsaved changes"><div class="top"><span class="what" role="status"><b>${busy ? 'Saving…' : `${changes} unsaved ${changes === 1 ? 'change' : 'changes'}`}</b></span>
        <button type="button" class="btn" ${discard} ${busy ? 'disabled' : ''}>Discard</button><button type="submit" form="${form}" class="btn primary" ${busy ? 'disabled' : ''}>${label}</button></div></div>`;
    },
    // How the open part works: the one collapsed hint of the screen, in the side panel as on Review.
    // A part with nothing to explain has no hint.
    hint(...paragraphs) {
      if (!hintBox) return;
      const text = paragraphs.filter(Boolean);
      hintBox.innerHTML = text.map((p) => `<p>${p}</p>`).join('');
      hintBox.closest('.stage-hint').style.display = text.length ? '' : 'none';
    },
    // A problem: the icon, one sentence and the button named after the fix (the row of Needs attention on Digest).
    problem(text, fix, data = '', st = 'fail', alert = true) {
      return `<ul class="attn problem-row"><li>${App.st(st, st === 'fail' ? 'Failed' : 'Attention')}<span${alert ? ' role="alert"' : ''}>${text}</span><button type="button" class="btn" ${data}>${esc(fix)}</button></li></ul>`;
    },
    // Under 900px the parts are one select; the parts where something waits for the user stand beside it.
    navSync() {
      if (!pick) return;
      const tabs = [...nav.querySelectorAll('.tab[data-view]')];
      const text = (t) => { const n = t.querySelector('.n').textContent.trim(); return `${t.querySelector('.name').textContent}${n ? ` · ${n}` : ''}`; };
      let html = '';
      for (const el of nav.children) {
        if (el.matches('.label')) continue;
        const group = el.previousElementSibling?.matches('.label') ? el.previousElementSibling.textContent : '';
        const options = [...el.querySelectorAll('.tab[data-view]')].map((t) => `<option value="${t.dataset.view}" ${t.getAttribute('aria-selected') === 'true' ? 'selected' : ''}>${esc(text(t))}</option>`).join('');
        html += group ? `<optgroup label="${esc(group)}">${options}</optgroup>` : options;
      }
      pick.innerHTML = html;
      waits.innerHTML = tabs.filter((t) => t.getAttribute('aria-selected') !== 'true' && t.querySelector('.n').textContent.trim())
        .map((t) => `<button type="button" class="tab plain" data-jump="${t.dataset.view}"><span class="name">${esc(t.querySelector('.name').textContent)}</span><span class="n">${esc(t.querySelector('.n').textContent)}</span></button>`).join('');
    },
    jump(id) { nav.querySelector(`.tab[data-view="${id}"]`)?.click(); },
  };
  if (!window.LEAN) return;

  const row = document.createElement('div');
  row.className = 'nav-pick';
  row.innerHTML = '<select class="f" id="nav-select" aria-label="Part of Settings"></select><span class="nav-wait"></span>';
  nav.after(row);
  pick = row.querySelector('select'); waits = row.querySelector('.nav-wait');
  pick.addEventListener('change', () => window.LS.jump(pick.value));
  // A button anywhere on the page that leads to another part of Settings.
  document.addEventListener('click', (e) => { const b = e.target.closest('[data-jump]'); if (b) window.LS.jump(b.dataset.jump); });

  const grow = document.createElement('div');
  grow.className = 'grow';
  const card = document.createElement('section');
  card.className = 'card collect stage-hint';
  card.setAttribute('aria-label', 'How this part works');
  card.innerHTML = `<h2><button type="button" class="hint-toggle" aria-expanded="false" aria-controls="part-hint">How it works${CHEV}</button></h2><div class="hint" id="part-hint" hidden></div>`;
  side.append(grow, card);
  hintBox = card.querySelector('#part-hint');
  const toggle = card.querySelector('.hint-toggle');
  toggle.addEventListener('click', () => { const open = toggle.getAttribute('aria-expanded') !== 'true'; toggle.setAttribute('aria-expanded', String(open)); hintBox.hidden = !open; });

  // The save bar stands over the end of the pane: a field reached by Tab scrolls clear of it.
  // The sheet scrolls on a desktop, the page on a phone: both keep the room.
  const pane = document.getElementById('sheet');
  const padForBar = () => {
    const bar = pane.querySelector('.savebar'), pad = bar ? `${bar.offsetHeight + 8}px` : '';
    pane.style.scrollPaddingBottom = pad; document.documentElement.style.scrollPaddingBottom = pad;
  };
  new MutationObserver(padForBar).observe(pane, { childList: true, subtree: true });
  addEventListener('resize', padForBar);
})();
