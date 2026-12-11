// The funnel: every vacancy ever found, how far it went and where the rest are now.
// Compact: it stands in the middle column of the Digest. A branch carries its number and one or two words;
// the whole phrase is in its bubble. Every vacancy is in exactly one branch.
(() => {
  // kind: 'wait' is still in the pipeline, 'out' has left it.
  const STAGES = [
    { name: 'Found', n: 455, exits: [[128, 'not loaded yet', 'wait', 'pending'], [145, 'filtered by title', 'out', 'filtered'], [13, 'merged with an earlier posting', 'out', 'merged']] },
    { name: 'Fully loaded', n: 169, exits: [[149, 'filtered by hard rules', 'out', 'filtered'], [2, 'waiting for evaluation', 'wait', 'to evaluate']] },
    { name: 'Rated', n: 18, exits: [[5, 'new in Review', 'wait', 'new'], [3, 'on the watch list', 'wait', 'watched'], [6, 'rejected by you', 'out', 'rejected']] },
    { name: 'Shortlisted', n: 4, exits: [[2, 'to apply', 'wait', 'to apply']] },
    { name: 'Applied', n: 2, exits: [] },
  ];
  // ?big shows the same chart after a year of collecting.
  if (new URLSearchParams(location.search).has('big')) {
    const big = [[15612, [5210, 6890, 380]], [3132, [2764, 18]], [350, [41, 12, 259]], [38, [6]], [21, []]];
    big.forEach(([n, ex], i) => { STAGES[i].n = n; ex.forEach((v, j) => { STAGES[i].exits[j][0] = v; }); });
    STAGES[4].n = 21; STAGES[3].exits.push([11, 'closed by the employer', 'out', 'closed']);
  }
  // From a thousand on every count is written short; the bubble has the exact number.
  const short = (n) => n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, '') + 'k' : String(n);
  const esc = (t) => t.replace(/"/g, '&quot;');
  // The width of a label in the face and size it is drawn in, so that two labels never run into each other.
  const ruler = document.createElement('canvas').getContext('2d');
  const wide = (text, num) => {
    const css = getComputedStyle(document.documentElement);
    ruler.font = num ? `500 ${css.getPropertyValue('--t-meta')} ${css.getPropertyValue('--font-num')}` : `400 ${css.getPropertyValue('--t-meta')} ${css.getPropertyValue('--font-ui')}`;
    return ruler.measureText(text).width;
  };
  const TOP = 42, MAIN = 34, NODE = 6, MIN = 3, LAST = 44, ROW = 30;
  const band = (x1, y1, x2, y2, t, cls) => {
    const m = (x1 + x2) / 2;
    return `<path class="${cls}" d="M${x1} ${y1} C${m} ${y1} ${m} ${y2} ${x2} ${y2} V${y2 + t} C${m} ${y2 + t} ${m} ${y1 + t} ${x1} ${y1 + t} Z"/>`;
  };
  // Drawn one to one in the width of its box, so the text keeps the sizes of the screen.
  function draw(W) {
    const col = (W - LAST) / (STAGES.length - 1);
    // Thickness is not to scale: it grows with the root of the count, so that 21 of 12 000 is still a band.
    const h = (n) => Math.max(MAIN * (n / STAGES[0].n) ** 0.38, MIN);
    let svg = '', bottom = TOP + MAIN;
    // Labels drawn so far: a branch moves down past any label of an earlier column that reaches into its place.
    const taken = [];
    const free = (x1, x2, y) => taken.every((b) => x2 < b.x1 || x1 > b.x2 || y + ROW <= b.y || y >= b.y + ROW);
    STAGES.forEach((s, i) => {
      const x = Math.round(i * col), next = STAGES[i + 1];
      // A count written short has the exact number in its bubble; a whole one repeats nothing.
      const exact = short(s.n) === String(s.n) ? '' : ` tabindex="0" data-tip="${s.name}: ${s.n}"`;
      svg += `<g${exact}><text class="s-name" x="${x}" y="11">${s.name}</text><text class="s-num" x="${x}" y="30">${short(s.n)}</text></g>`;
      const cont = next ? h(next.n) : 0;
      if (next) svg += band(x + NODE, TOP, Math.round((i + 1) * col), TOP, cont, 'flow');
      let sy = TOP + cont, cursor = TOP + cont + 10;
      s.exits.forEach(([n, label, kind, word]) => {
        const t = h(n), e = Math.max(t, 5), tx = x + 18, lx = tx + NODE + 4, x2 = lx + Math.max(wide(short(n), true), wide(word));
        let ty = Math.max(cursor, sy);
        while (!free(tx, x2 + 6, ty)) ty += 2;
        taken.push({ x1: tx, x2: x2 + 6, y: ty });
        // The number, and its word on the line below: a label never reaches the next column.
        svg += `<g tabindex="0" data-tip="${esc(`${n} ${label}`)}">${band(x + NODE, sy, tx, ty, t, 'exit ' + kind)}<rect class="end ${kind}" x="${tx}" y="${ty}" width="${NODE}" height="${e}" rx="1.5"/>` +
          `<text class="s-exit ${kind}" x="${lx}" y="${ty + 10}">${short(n)}</text><text class="s-word" x="${lx}" y="${ty + 24}">${word}</text></g>`;
        sy += t; cursor = ty + Math.max(t, ROW) + 4; bottom = Math.max(bottom, ty + Math.max(t, ROW));
      });
      svg += `<rect class="node" x="${x}" y="${TOP}" width="${NODE}" height="${Math.max(h(s.n), sy - TOP)}" rx="1.5"/>`;
    });
    const H = Math.ceil(bottom) + 2, said = STAGES.map((s) => `${s.name} ${s.n}`).join(', ');
    return `<svg class="sankey" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" role="img" aria-label="Funnel, all time: ${said}">${svg}</svg>
      <p class="sankey-legend"><span class="wait"></span>waiting<span class="out"></span>out<i>widths not to scale</i></p>`;
  }
  window.drawSankey = (el) => {
    const paint = () => { el.innerHTML = draw(Math.max(Math.floor(el.clientWidth), 280)); };
    paint();
    new ResizeObserver(paint).observe(el);
    // The labels are measured in the faces of the page: once they are loaded the chart is drawn again.
    document.fonts?.ready.then(paint);
  };
})();
