// The proposal for the sheet of stage pictures: the strip and the tiles as Review and Digest draw them now
// (App.shell and App.flow of app.js), in their states. No caption under a tile: the bubble of the tile has the details.
// The numbers are those of Digest. A state the shared drawing has no switch for (a collection that runs, a blocked
// source, nothing waiting) is put on the drawn stages here.
window.LeanPipeline = (() => {
  // id, name of the button, the `eval` of app.js it needs.
  const STATES = [
    ['idle', 'Idle'], ['collect', 'Collect runs'], ['evaluate', 'Evaluate runs', 'running'], ['blocked', 'Source blocked'],
    ['failed', 'Evaluation stopped', 'key-error'], ['clear', 'Nothing waits'],
  ];
  const state = () => STATES.find(([id]) => id === location.hash.slice(1)) ?? STATES[0];
  const PLAY = '<svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 1 L11 6 L2 11 Z"/></svg>';
  const STOP = '<svg viewBox="0 0 12 12" aria-hidden="true"><rect x="2" y="2" width="8" height="8" rx="1"/></svg>';
  // The marks: a word or two beside each, the rest in the bubble.
  const MARKS = [
    ['<span class="bdg you">5</span>', 'wait for you', 'Vacancies to review, applications to send'],
    ['<span class="bdg ai has">AI<b>2</b></span>', 'wait for evaluation', 'By the agent or by the built-in evaluation'],
    ['<span class="bdg ai">AI</span>', 'nothing to evaluate', 'AI evaluates at this stage; no vacancy waits for it now'],
    ['<span class="bdg warn">!</span>', 'a problem', 'A source is blocked, the daily budget ran out or a run failed'],
    [`<span class="run">${PLAY}</span>`, 'start', 'Collect now, or evaluate with the built-in evaluation; grey while nothing can start'],
    [`<span class="run stop">${STOP}</span>`, 'stop', 'Stop the built-in evaluation'],
  ];

  const stages = (key) => document.querySelectorAll(`.stage[data-stage="${key}"]`);
  const link = (li) => li.querySelector('a.tile, a[data-tip]');
  // The bubble of a stage: its name, then the parts that `change` keeps or adds.
  function retip(key, change) {
    for (const li of stages(key)) {
      const a = link(li), [name, rest = ''] = a.dataset.tip.split(/: (.*)/s);
      const tip = [name, change(rest.split('; ').filter(Boolean)).join('; ')].filter(Boolean).join(': ');
      a.dataset.tip = tip; a.setAttribute('aria-label', tip);
    }
  }
  function apply(id) {
    if (id === 'collect') {
      for (const li of stages('collect')) { li.classList.add('running'); li.querySelector('.run').disabled = true; }
      retip('collect', (parts) => ['LinkedIn, page 2 of 10', ...parts]);
    }
    if (id === 'blocked') {
      for (const li of stages('collect')) {
        li.classList.add('warned');
        const tile = li.querySelector('.tilewrap');
        if (tile) tile.querySelector('.tile').insertAdjacentHTML('afterend', '<span class="bdg warn">!</span>');
        else li.querySelector('a .word').insertAdjacentHTML('afterend', '<span class="cnt warn">!</span>');
      }
      retip('collect', (parts) => ['LinkedIn blocked on page 2 · next after 12:00', ...parts]);
    }
    if (id === 'clear') {
      document.querySelectorAll('.stage .bdg.you, .stage .cnt.you').forEach((el) => el.remove());
      document.querySelectorAll('.stage .bdg.ai').forEach((el) => { el.classList.remove('has'); el.textContent = 'AI'; });
      document.querySelectorAll('.stage .cnt.ai').forEach((el) => { el.classList.add('none'); el.textContent = 'AI'; });
      const waits = /^\d+ (wait|new|to apply|skipped|not loaded)/;
      for (const key of ['collect', 'evaluate', 'review', 'prepare']) retip(key, (parts) => parts.filter((p) => !waits.test(p)));
    }
  }

  function draw() {
    const [id] = state();
    document.querySelector('.wrap').innerHTML = `<h1>Pipeline pictures</h1>
      <div class="states seg" role="group" aria-label="Demo state">${STATES.map(([s, name]) => `<button type="button" data-state="${s}" aria-pressed="${s === id}">${name}</button>`).join('')}</div>
      <section class="option"><h2>Strip</h2>
        <div class="lp-strip"><nav id="rail" hidden></nav><header class="topbar"><ol class="strip" id="strip"></ol></header></div></section>
      <section class="option"><h2>Digest</h2><ol class="flow" id="flow"></ol></section>
      <section class="option"><h2>Marks</h2>
        <dl class="legend">${MARKS.map(([mark, word, tip]) => `<div tabindex="0" data-tip="${tip}"><dt>${mark}</dt><dd>${word}</dd></div>`).join('')}</dl></section>`;
    // Review is the open screen of the strip; Digest has no open stage.
    App.shell('review');
    document.getElementById('flow').innerHTML = App.flow(true);
    apply(id);
  }

  function start() {
    draw();
    // A built-in run started or stopped here draws the stages again: the state of the sheet goes back on them.
    document.addEventListener('evalchange', () => apply(state()[0]));
    document.addEventListener('click', (e) => {
      const b = e.target.closest('[data-state]');
      if (!b) return;
      const [id, , ev] = STATES.find(([s]) => s === b.dataset.state);
      const url = new URL(location.href);
      if (ev) url.searchParams.set('eval', ev); else url.searchParams.delete('eval');
      url.hash = id;
      const same = url.search === location.search;
      location.assign(url);
      if (same) location.reload();
    });
  }
  return { start };
})();
