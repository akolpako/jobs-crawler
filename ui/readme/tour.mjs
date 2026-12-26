// The pictures of the README, taken from the running UI: `scripts/readme-images.sh` starts the server of the e2e
// tests (made-up data, no way out of the machine) and runs this file against it.
//
//   node ui/readme/tour.mjs <server> <output folder> [light|dark] [scene…]
//
// A film scene (`onboarding`, `tour`) writes its frames into `<output>/<scene>-<theme>/` with a list of them and
// the time each one stays (`<scene>.ffconcat`), which ffmpeg turns into a GIF. A frame is a screenshot of a settled
// page, so a film has as many frames as the page had states, not 25 a second: a few hundred kilobytes instead of
// megabytes. The scene `screens` writes one PNG per close-up and theme, `<output>/<name>-<theme>.png`. Without a scene
// all of them are taken.
import { mkdir, rm, writeFile } from 'node:fs/promises';
import path from 'node:path';

import { chromium } from '@playwright/test';

import { inventedPdf } from '../e2e/invented-pdf.ts';

const [server, out, theme = 'light', ...asked] = process.argv.slice(2);
if (!server || !out) {
  console.error('Usage: node tour.mjs <server> <output folder> [light|dark] [scene…]');
  process.exit(2);
}

const SIZE = { width: 1280, height: 800 };
/** Of a screenshot: a window of its own, tall enough for a whole pane. */
const SCREEN = { width: 1000, height: 1500 };
/** Height to width of every screenshot: they stand side by side in the README. */
const SHAPE = 386 / 630;
/** The invented person of the e2e tests, who knows most of what the shortlisted vacancy asks for. */
const CV = [
  'Mira Beispiel',
  'Senior Java Engineer',
  'mira.beispiel@example.com',
  'PROFILE',
  'Backend engineer with nine years on the JVM, the last four in payments.',
  'EXPERIENCE',
  'Senior Software Engineer, Halvorsen Logistics AG, 03/2021 - present',
  'Designed the event model of the billing platform with Kafka.',
  'Software Engineer, Brennwald Insurance, 03/2018 - 02/2021',
  'EDUCATION',
  'MSc Computer Science, Example University, 2016',
  'SKILLS',
  'Java, Spring, Kafka, PostgreSQL, REST, OpenAPI, JUnit',
];
/** The site only the test server has: a real installation does not show it, so the film hides its card. */
const TEST_ONLY_SITE = 'examplejobs site';

/** The pointer and the key pressed, drawn into the page: a screenshot has neither. */
function overlay([hiddenSite, pointerShown]) {
  const place = () => {
    if (document.getElementById('readme-style')) return;
    const style = document.createElement('style');
    style.id = 'readme-style';
    style.textContent = `
      #readme-pointer { position: fixed; left: 0; top: 0; width: 22px; height: 22px; z-index: 2147483647;
        pointer-events: none; transform: translate(640px, 400px); }
      #readme-pointer.down::after { content: ''; position: absolute; left: -15px; top: -15px; width: 30px;
        height: 30px; border-radius: 50%; background: rgba(91, 61, 245, 0.28); }
      #readme-key { position: fixed; right: 24px; bottom: 52px; z-index: 2147483646; pointer-events: none;
        display: none; align-items: center; gap: 8px; padding: 8px 12px; border-radius: 10px;
        background: rgba(20, 20, 30, 0.88); color: #fff; font: 500 13px/1 system-ui, sans-serif;
        border: 1px solid rgba(255, 255, 255, 0.28); }
      #readme-key.on { display: flex; }
      app-sites-step .src:has(input[aria-label$="${hiddenSite}"]) { display: none; }
      #readme-key kbd { min-width: 22px; padding: 5px 7px; border-radius: 6px; background: #fff; color: #14141e;
        font: 600 13px/1 ui-monospace, monospace; text-align: center; }`;
    const pointer = document.createElement('div');
    pointer.id = 'readme-pointer';
    pointer.innerHTML =
      '<svg viewBox="0 0 22 22" width="22" height="22"><path d="M3 2 L3 17 L7.2 13.4 L10 19.6 L12.6 18.4 L9.8 12.4 L15.4 12.2 Z" fill="#14141e" stroke="#fff" stroke-width="1.4" stroke-linejoin="round"/></svg>';
    const key = document.createElement('div');
    key.id = 'readme-key';
    document.documentElement.append(style);
    if (!pointerShown) return;
    document.documentElement.append(pointer, key);
    const at = sessionStorage.getItem('readme-pointer');
    if (at) pointer.style.transform = at;
  };
  if (document.documentElement) place();
  document.addEventListener('DOMContentLoaded', place);
  // The onboarding shows the address to connect the agent to: the film shows an installation's, not the test server's.
  new MutationObserver(() => {
    const texts = document.createTreeWalker(document, NodeFilter.SHOW_TEXT);
    while (texts.nextNode()) {
      const text = texts.currentNode;
      if (text.data.includes(location.host))
        text.data = text.data.replaceAll(location.host, 'localhost:8731');
    }
  }).observe(document, { childList: true, subtree: true, characterData: true });
}

class Film {
  frames = [];
  at = { x: SIZE.width / 2, y: SIZE.height / 2 };

  constructor(page, dir) {
    this.page = page;
    this.dir = dir;
  }

  /** The page as it stands, shown for `ms`. */
  async hold(ms) {
    const file = `${String(this.frames.length).padStart(4, '0')}.png`;
    await this.page.screenshot({ path: path.join(this.dir, file), animations: 'disabled' });
    this.frames.push({ file, ms });
  }

  /** What the page does by itself over `ms`, a frame every `every`: a text being typed, a greeting changing. */
  async watch(ms, every = 200) {
    for (let passed = 0; passed < ms; passed += every) {
      await this.hold(every);
      await this.page.waitForTimeout(every);
    }
  }

  /** Waits for the page to come to rest after an action. */
  async settle(ms = 350) {
    await this.page.waitForTimeout(ms);
  }

  async #point(x, y, down = false) {
    this.at = { x, y };
    await this.page.mouse.move(x, y);
    await this.page.evaluate(
      ([px, py, pressed]) => {
        const pointer = document.getElementById('readme-pointer');
        if (!pointer) return;
        pointer.style.transform = `translate(${px}px, ${py}px)`;
        pointer.classList.toggle('down', pressed);
        sessionStorage.setItem('readme-pointer', pointer.style.transform);
      },
      [x, y, down],
    );
  }

  /** Moves the pointer to the middle of `target` in a few frames. */
  async glide(target) {
    await target.scrollIntoViewIfNeeded();
    const box = await target.boundingBox();
    if (!box) throw new Error('Nothing to point at');
    const to = { x: box.x + box.width / 2, y: box.y + box.height / 2 };
    const from = this.at;
    const steps = Math.max(
      3,
      Math.min(8, Math.round(Math.hypot(to.x - from.x, to.y - from.y) / 110)),
    );
    for (let step = 1; step <= steps; step++) {
      const t = step / steps;
      const eased = t < 0.5 ? 2 * t * t : 1 - (-2 * t + 2) ** 2 / 2;
      await this.#point(from.x + (to.x - from.x) * eased, from.y + (to.y - from.y) * eased);
      await this.hold(45);
    }
  }

  /** Points at `target`, clicks it and shows the result for `ms`. */
  async click(target, ms = 1200) {
    await this.#key(null);
    await this.glide(target);
    await this.#point(this.at.x, this.at.y, true);
    await this.hold(140);
    await target.click();
    await this.#point(this.at.x, this.at.y, false);
    await this.settle();
    await this.hold(ms);
  }

  /** Presses `key`, names it in the corner and shows the result for `ms`. */
  async press(key, label, ms = 1100) {
    await this.#key([key, label]);
    await this.hold(260);
    await this.page.keyboard.press(key);
    await this.settle();
    await this.hold(ms);
  }

  async #key(shown) {
    await this.page.evaluate((key) => {
      const box = document.getElementById('readme-key');
      if (!box) return;
      box.classList.toggle('on', key !== null);
      box.replaceChildren();
      if (key === null) return;
      const cap = document.createElement('kbd');
      cap.textContent = key[0];
      box.append(cap, key[1]);
    }, shown);
  }

  /** Opens `url` and shows it for `ms`. */
  async open(url, ms = 1500) {
    await this.page.goto(url);
    await this.page.waitForLoadState('networkidle');
    await this.settle();
    await this.#point(this.at.x, this.at.y);
    await this.hold(ms);
  }

  /** The list of frames for ffmpeg; the last one is named twice, or its time is lost. */
  async close(name) {
    const lines = ['ffconcat version 1.0'];
    for (const { file, ms } of this.frames)
      lines.push(`file '${file}'`, `duration ${(ms / 1000).toFixed(3)}`);
    lines.push(`file '${this.frames.at(-1).file}'`);
    await writeFile(path.join(this.dir, `${name}.ffconcat`), lines.join('\n') + '\n');
    const seconds = this.frames.reduce((sum, frame) => sum + frame.ms, 0) / 1000;
    console.log(`${name}: ${this.frames.length} frames, ${seconds.toFixed(1)} s`);
  }
}

/** A new installation: the ten pages of Onboarding, two countries, then the empty app. */
async function onboarding(film, page, request) {
  await request.post(`${server}/e2e/reset-empty`);
  const next = async (to, ms) => {
    await film.click(page.getByRole('button', { name: 'Next' }), 0);
    await page
      .locator('.sr[aria-live=polite]')
      .filter({ hasText: `Step ${to} of 10` })
      .waitFor();
    await film.settle();
    await film.hold(ms);
  };

  await film.open('/', 1800);
  await next(2, 900);
  await film.click(page.getByRole('button', { name: /Spain/ }), 1300);
  await next(3, 900);
  await film.click(page.getByRole('button', { name: 'backend', exact: true }), 500);
  await film.click(page.getByRole('button', { name: 'kotlin', exact: true }), 1200);
  await next(4, 1800);
  await next(5, 2000);
  await next(6, 2000);
  await next(7, 1500);
  await film.click(page.getByRole('switch', { name: 'Collect from jobs.ch' }), 500);
  await film.click(page.getByRole('switch', { name: 'Collect from Tecnoempleo' }), 1300);
  await next(8, 0);
  await film.watch(4100);
  await film.hold(1200);
  await next(9, 900);
  await film.click(page.getByRole('radio', { name: /No CV/ }), 900);
  await next(10, 3200);
}

/** The month of a search the tour and the screens show (`ReadmeData`), with a CV and a made-up key. */
async function searchOfAMonth(request) {
  const done = async (response) => {
    if (!response.ok()) throw new Error(`${response.url()} answered ${response.status()}`);
  };
  await done(await request.post(`${server}/e2e/readme`));
  // The CV before the key: with a key stored, an upload asks for advice by itself.
  await done(
    await request.post(`${server}/api/cv`, {
      multipart: {
        file: {
          name: 'CV_Mira_Beispiel.pdf',
          mimeType: 'application/pdf',
          buffer: inventedPdf(CV),
        },
      },
    }),
  );
  await done(
    await request.put(`${server}/api/model/providers/anthropic`, {
      data: { key: 'sk-ant-e2e-invented-0000-Xq7d' },
    }),
  );
  // A key alone switches no task on: every task follows Balanced.
  const plan = await request.get(`${server}/api/model/plan`);
  await done(plan);
  const stored = await plan.json();
  const tasks = stored.tasks.map((task) => ({ ...task, choice: 'preset', tier: 'balanced' }));
  await done(await request.put(`${server}/api/model/plan`, { data: { ...stored, tasks } }));
}

/** A day with the app: what was filtered out and why, the review with the keyboard, an application sent. */
async function tour(film, page, request) {
  await searchOfAMonth(request);
  const stage = (name) => page.locator(`app-pipeline li[data-stage="${name}"] a:not(.run)`);

  await film.open('/digest', 2600);

  // Evaluate opens on its empty queue: the film goes on once Filtered is on the screen.
  await film.click(stage('evaluate'), 0);
  await film.click(page.locator('app-screen-nav').getByRole('button', { name: /^Filtered/ }), 3000);

  await film.click(stage('review'), 3000);
  await film.press('s', 'shortlist', 2200);
  await film.click(page.getByRole('tab').filter({ hasText: 'Red' }), 1800);

  await film.click(stage('prepare'), 2600);
  await film.click(page.getByRole('button', { name: 'Mark applied' }), 900);
  await film.click(
    page.getByRole('alertdialog').getByRole('button', { name: 'Mark applied' }),
    900,
  );

  await film.click(stage('applied'), 3200);
}

/** The close-ups of the README's table, each of one function: a part of a screen, large enough to read. */
async function screens(page, request, dir, theme) {
  await searchOfAMonth(request);
  await page.setViewportSize(SCREEN);
  /** `width` pixels of the page from the corner of `target`, `margin` pixels around it. */
  const shot = async (name, url, target, width, margin = 0) => {
    await page.goto(url);
    await page.waitForLoadState('networkidle');
    await target.waitFor();
    await page.waitForTimeout(350);
    const box = await target.boundingBox();
    await page.screenshot({
      path: path.join(dir, `${name}-${theme}.png`),
      animations: 'disabled',
      clip: {
        x: Math.ceil(box.x) - margin,
        y: Math.ceil(box.y) - margin,
        width,
        height: Math.round(width * SHAPE),
      },
      scale: 'device',
    });
  };
  const pane = page.locator('section.pane');

  await shot('filtered', '/evaluate?view=filtered', pane, 520);
  await shot('rated', '/review', pane, 506);
  await shot('rules', '/settings/criteria', page.locator('app-criteria-part').first(), 630, 16);
  await shot('prepare', '/prepare?list=apply', pane, 520);
  console.log('screens: 4 pictures');
}

const FILMS = { onboarding, tour };
const SCENES = { ...FILMS, screens };
const names = asked.length > 0 ? asked : Object.keys(SCENES);
const browser = await chromium.launch();
try {
  for (const name of names) {
    const scene = SCENES[name];
    if (!scene) throw new Error(`No scene ${name}: ${Object.keys(SCENES).join(', ')}`);
    const filmed = name in FILMS;
    const context = await browser.newContext({
      viewport: SIZE,
      baseURL: server,
      colorScheme: theme,
      deviceScaleFactor: filmed ? 1 : 2,
    });
    await context.addInitScript(overlay, [TEST_ONLY_SITE, filmed]);
    const page = await context.newPage();
    await mkdir(out, { recursive: true });
    if (filmed) {
      const dir = path.join(out, `${name}-${theme}`);
      await rm(dir, { recursive: true, force: true });
      await mkdir(dir);
      const film = new Film(page, dir);
      await scene(film, page, context.request);
      await film.close(name);
    } else {
      await scene(page, context.request, out, theme);
    }
    await context.close();
  }
} finally {
  await browser.close();
}
