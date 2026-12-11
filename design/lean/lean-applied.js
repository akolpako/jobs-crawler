// The proposal for Applied (house-rules.md). applied.html calls these where `window.LEAN` is set; they read the
// page's own data and helpers (APPS, statusOf, followUp, day, esc…) when they are called.
window.LeanApplied = (() => {
  const count = (s) => APPS.filter((a) => statusOf(a) === s).length;
  const parts = (list) => list.filter(([n]) => n).map(([n, w]) => `${n} ${w}`).join(', ');

  // The funnel of Digest counts the vacancies that went through the pipeline: 2 applied. So two applications of the
  // list come from Prepare and the others were registered by hand, as an application sent before the first
  // collection is.
  // The days move with the "today" of the other screens, 10 Dec; the CV is Mira Beispiel's, as in Prepare; Halden Pay
  // waits in Prepare, so the offer here is another company. Returns the new today.
  const SHIFT = 9;
  const later = (iso) => new Date(Date.parse(iso) + SHIFT * 864e5).toISOString().slice(0, 10);
  const OFFER = { company: 'Oberwald Payments AG', role: 'Principal Engineer, Card Processing' };
  function fromPipeline(apps) {
    const path = (p) => p.replace(/Andrea_Muster/g, 'Mira_Beispiel').replace(/Halden Pay/g, OFFER.company.replace(/ AG$/, ''));
    for (const a of apps) {
      if (a.id !== 'a-aareblick' && a.id !== 'a-brisago') a.vacancyId = null;
      a.appliedAt = later(a.appliedAt);
      a.events = a.events.map((e) => ({ ...e, at: later(e.at), note: e.note?.replace(/^No response/, 'No answer').replace('answer by 5 Dec', 'answer by 14 Dec') ?? null }));
      if (a.notePath) a.notePath = path(a.notePath);
      a.files = a.files.map(([k, p]) => [k, path(p)]);
    }
    const offer = apps.find((a) => a.id === 'a-halden');
    if (offer) Object.assign(offer, OFFER, { companyId: 'oberwald', vacancyId: null, link: 'https://www.jobs.ch/en/vacancies/detail/5b0e77c1/' });
    return later('2026-12-01');
  }
  // "today" and "yesterday" stand for themselves; other days as 13 Nov.
  const when = (iso) => { const n = days(iso); return n === 0 ? 'today' : n === 1 ? 'yesterday' : day(iso); };

  // The segments carry the counts; what the metric strip said under its numbers is the bubble of a segment.
  function segTips(body) {
    const follow = APPS.map(followUp).filter(Boolean);
    const tips = [
      parts([[count('applied'), 'applied'], [count('interview'), 'interview'], [count('offer'), 'offer']]),
      parts([[follow.filter((f) => f.kind === 'due').length, 'to follow up'], [follow.filter((f) => f.kind !== 'due').length, 'with no answer after a follow-up']]),
      parts([[count('rejected'), 'rejected'], [count('withdrawn'), 'withdrawn'], [count('no_response'), 'no answer']]),
    ];
    body.querySelectorAll('.seg button').forEach((b, i) => { if (tips[i]) b.dataset.tip = tips[i]; });
  }

  // A row: the day applied stands in its column; Last activity speaks only when something happened after it. The status
  // Applied is the default and is not printed; the quiet days are not printed while the reminder says them.
  function row(a) {
    const s = statusOf(a), last = a.events.at(-1), f = followUp(a);
    const what = last ? esc(last.note ?? STATUS[last.status]) : '';
    const n = days(lastAt(a));
    const quiet = !f && (s === 'applied' || s === 'interview') && n > 0 ? `no news for ${n} day${n === 1 ? '' : 's'}` : '';
    const at = [last ? when(last.at) : '', quiet].filter(Boolean).join(' · ');
    return `<tr data-row="${a.id}" class="${a.id === current ? 'is-current' : ''}">
      <td class="app-cell"><span class="who">${App.avatar(a.company)}<span><b data-tip="${esc(a.role)}" data-tip-cut>${esc(a.role)}</b><span>${esc(a.company)}<span class="sent-narrow"> · ${when(a.appliedAt)}</span></span></span></span></td>
      <td class="nowrap muted wide">${when(a.appliedAt)}</td>
      <td class="st-cell">${s === 'applied' ? '' : pill(s)}${tag(f)}</td>
      <td class="last wide">${what ? `<span class="what" data-tip="${what}" data-tip-cut>${what}</span>` : ''}${at ? `<span class="when">${at}</span>` : ''}</td></tr>`;
  }

  // One page needs no pager: the segment has its count.
  function pager(total) {
    if (total <= SIZE) return '';
    const first = page * SIZE + 1, last = Math.min((page + 1) * SIZE, total);
    return `<nav class="dt-foot" aria-label="Pages of applications"><span tabindex="0" data-tip="Newest applied first">${first}–${last} of ${total}</span><span class="buttons">
      <button type="button" class="btn" data-page="-1" ${page === 0 ? 'disabled' : ''}>Previous</button><button type="button" class="btn" data-page="1" ${last >= total ? 'disabled' : ''}>Next</button></span></nav>`;
  }

  const emptyAll = () => `<div class="clear show"><span class="tick"><svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="M22 2 11 13M22 2l-7 20-4-9-9-4Z"/></svg></span><h3>Nothing applied yet</h3>
    <p>Mark a vacancy as applied in Prepare, or register an application you sent yourself.</p>
    <div class="acts"><a class="btn primary" href="prepare.html">Go to Prepare</a></div></div>`;
  const loadError = () => `<ul class="attn load-fail"><li>${App.st('fail', 'Failed')}<span role="alert">The applications did not load: the server did not answer.</span><button type="button" class="btn">Try again</button></li></ul>`;

  // The facts strip of the Review pane: only what is recorded.
  function info(a) {
    const host = a.link ? new URL(a.link).host.replace(/^www\./, '') : null;
    const facts = [
      // Applied is the default; under the row on a phone the row shows the status already.
      statusOf(a) !== 'applied' && !narrow.matches && ['Status', pill(statusOf(a))],
      ['Applied', when(a.appliedAt)],
      a.channel && ['Channel', esc(a.channel)],
      a.salary && ['Salary', esc(a.salary)],
      a.link && ['Posting', `<a href="${a.link}" target="_blank" rel="noopener" data-tip="${a.link}">${host} ↗</a>`],
    ].filter(Boolean);
    return `<section><dl class="grid-facts">${facts.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl></section>`;
  }

  // What happened after the application; the day it was sent is the fact above.
  function events(a) {
    if (!a.events.length) return '';
    const items = [...a.events].reverse().map((e) => e.status
      ? `<li class="status"><span class="ev-head"><time>${day(e.at)}</time>${pill(e.status)}</span>${e.note ? `<p>${esc(e.note)}</p>` : ''}</li>`
      : `<li class="note"><span class="ev-head"><time>${day(e.at)}</time></span><p>${esc(e.note)}</p></li>`);
    return `<section><h4>Events</h4><ol class="timeline">${items.join('')}</ol></section>`;
  }

  // File names; the whole path is the bubble and what a click copies.
  function files(a) {
    const KIND = { cv: 'CV', letter: 'Letter', other: 'Other' };
    const list = [...(a.notePath ? [['Note', a.notePath]] : []), ...a.files.map(([k, p]) => [KIND[k], p])];
    if (!list.length) return '';
    return `<section><h4>Files</h4><ul class="files">${list.map(([kind, path]) => `<li><span class="kind">${kind}</span><button type="button" class="mono path" data-copy="${esc(path)}" data-tip="Click to copy: ${esc(path)}" aria-label="Copy the path ${esc(path)}">${esc(path.split('/').pop())}</button></li>`).join('')}</ul></section>`;
  }

  // What waits for you: a sentence and the button that does it.
  function follow(a) {
    const f = followUp(a);
    if (!f || mode) return '';
    const [text, act, label] = f.kind === 'due' ? [`Quiet for ${f.days} days.`, 'note-follow', 'Note a follow-up']
      : [`No answer ${f.days} days after the follow-up.`, 'no-response', 'Mark no answer'];
    return `<ul class="attn pane-attn"><li>${App.st('idle', 'Quiet')}<span>${text}</span><button type="button" class="btn" data-act="${act}">${label}</button></li></ul>`;
  }

  function actions(a) {
    if (mode) return '';
    const s = statusOf(a), final = FINAL.includes(s);
    return `<div class="actions"><button type="button" class="btn primary" data-act="event" ${final ? `data-tip="${STATUS[s]} is final: only notes can be added."` : ''}>${addName(a)}</button><button type="button" class="btn" data-act="edit">Edit details</button>${a.vacancyId ? '<button type="button" class="btn" data-act="open">Open vacancy <kbd>o</kbd></button>' : ''}</div>`;
  }

  // A date field shows the day as the screen writes it, 10 Dec; what it holds for the form is the ISO day of a
  // hidden field, which it fills and announces as if typed there.
  const MON = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];
  function parseDay(text) {
    const t = text.trim().toLowerCase();
    if (t === 'today') return TODAY;
    if (t === 'yesterday') return new Date(Date.parse(TODAY) - 864e5).toISOString().slice(0, 10);
    const m = t.match(/^(\d{1,2})\s*([a-z]{3})[a-z]*\.?\s*(\d{4})?$/);
    const mm = m && MON.indexOf(m[2]);
    if (!m || mm < 0 || Number(m[1]) < 1 || Number(m[1]) > 31) return null;
    return `${m[3] ?? TODAY.slice(0, 4)}-${String(mm + 1).padStart(2, '0')}-${m[1].padStart(2, '0')}`;
  }
  function dateFields(root) {
    for (const iso of root.querySelectorAll('input[type=date]:not([hidden])')) {
      const text = document.createElement('input');
      text.className = 'field day-field'; text.type = 'text'; text.autocomplete = 'off'; text.inputMode = 'text';
      text.value = iso.value ? day(iso.value) : '';
      text.placeholder = day(TODAY);
      iso.hidden = true; iso.tabIndex = -1;
      iso.before(text);
      text.addEventListener('input', () => {
        const v = parseDay(text.value);
        text.setAttribute('aria-invalid', String(!v && !!text.value.trim()));
        if (!v) return;
        iso.value = v;
        iso.dispatchEvent(new Event('input', { bubbles: true }));
      });
    }
  }

  // One name for the button, the heading of its form and the submit; a final status takes notes only.
  const addName = (a) => (FINAL.includes(statusOf(a)) ? 'Add note' : 'Add event');

  // A note under a form goes into the bubble of an icon beside its heading.
  const formTip = (text) => App.st('info', text);

  // On a phone the pane opens under the tapped row, as the expanded row of Review: a row of its own after it.
  const narrow = matchMedia('(max-width: 899px)');
  let paneEl = null;
  function place() {
    paneEl ??= document.getElementById('pane');
    const sheetEl = document.querySelector('.sheet');
    const tr = narrow.matches && byId(current) && document.querySelector(`tr[data-row="${current}"]`);
    let holder = null;
    if (tr) {
      holder = tr.nextElementSibling?.classList.contains('pane-row') ? tr.nextElementSibling : null;
      if (!holder) {
        holder = document.createElement('tr');
        holder.className = 'pane-row';
        holder.innerHTML = '<td colspan="4"></td>';
        tr.after(holder);
      }
      holder.firstElementChild.append(paneEl);
    } else if (paneEl.parentElement !== sheetEl) {
      sheetEl.querySelector('.listcol').after(paneEl);
    }
    for (const other of document.querySelectorAll('tr.pane-row')) if (other !== holder) other.remove();
  }
  narrow.addEventListener('change', () => renderPane());

  // The key strip lists a key only while it does something; it starts behind "Keys ?", as in Review.
  function keys() {
    place();
    const strip = document.getElementById('keys');
    const a = byId(current);
    const list = [
      pageRows().length > 1 && '<span><kbd>j</kbd><kbd>k</kbd> move</span>',
      a?.vacancyId && !mode && '<span><kbd>o</kbd> open vacancy</span>',
      mode && '<span><kbd>Esc</kbd> close the form</span>',
      '<span><kbd>?</kbd> hide</span>',
    ].filter(Boolean);
    strip.innerHTML = `${list.join('')}<button type="button" class="keys-hide" data-keys="hide" aria-label="Hide key hints" aria-controls="keys">Hide</button>`;
    say();
  }
  const sheet = () => document.querySelector('.sheet');
  function say() { for (const b of document.querySelectorAll('[data-keys]')) b.setAttribute('aria-expanded', String(!sheet().classList.contains('keys-off'))); }
  function setKeys(open) {
    sheet().classList.toggle('keys-off', !open); say();
    document.querySelector(open ? '.keys-hide' : '.keys-show').focus({ preventScroll: true });
  }
  function startKeys() {
    const strip = document.querySelector('.sheet .keys');
    strip.id = 'keys'; strip.removeAttribute('aria-hidden');
    strip.insertAdjacentHTML('afterend', '<button type="button" class="keys-show" data-keys="show" aria-controls="keys">Keys <kbd>?</kbd></button>');
    sheet().classList.add('keys-off');
    document.addEventListener('click', (e) => { const b = e.target.closest('[data-keys]'); if (b) setKeys(b.dataset.keys === 'show'); });
    addEventListener('keydown', (e) => {
      if (e.key !== '?' || e.target.closest('input, textarea, select, [contenteditable]') || document.querySelector('dialog[open]')) return;
      const at = document.activeElement;
      sheet().classList.toggle('keys-off'); say();
      // `?` leaves the focus where it was, unless it stood on the button that is gone now.
      if (at?.matches('[data-keys]')) document.querySelector(sheet().classList.contains('keys-off') ? '.keys-show' : '.keys-hide').focus({ preventScroll: true });
    });
  }

  return { addName, dateFields, fromPipeline, segTips, row, pager, emptyAll, loadError, info, events, files, follow, actions, formTip, keys, startKeys };
})();
