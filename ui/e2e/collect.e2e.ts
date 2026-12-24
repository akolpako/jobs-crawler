import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectReadsInFull,
  expectStructure,
  expectWithin,
  layoutShifts,
  lowControls,
  scrollsSideways,
  SERVER,
  shiftScore,
  speaking,
  test,
} from './fixtures';

const PHONE = { width: 390, height: 844 };

/** The browser's clock of a screenshot whose runs keep their date and whose next run is always tomorrow. */
const A_WEEK_AFTER_THE_RUNS = new Date('2026-11-20T10:00:00+01:00');

/** A source name longer than any pane has room for, to stand in the select of the start form. */
const LONG_SOURCE = 'Example Systems Job Board of the Northern Cantons';

/**
 * How the start form lies in the list pane: its three controls in one row, each inside the pane, the label and the
 * button on one line with nothing cut, and neither the form nor the page scrolling sideways.
 */
function startFormLayout(page: Page) {
  return page.locator('app-runs-page .listcol').evaluate((pane) => {
    const form = pane.querySelector('form')!;
    const controls = [...form.querySelectorAll('select, label, button')];
    const box = pane.getBoundingClientRect();
    const boxes = controls.map((control) => control.getBoundingClientRect());
    const lines = (element: Element) => {
      const text = document.createRange();
      text.selectNodeContents(element);
      const rects = [...text.getClientRects()].filter((rect) => rect.height > 0);
      const top = Math.min(...rects.map((rect) => rect.top));
      const bottom = Math.max(...rects.map((rect) => rect.bottom));
      return bottom - top < 2 * parseFloat(getComputedStyle(element).fontSize) ? 1 : 2;
    };
    const middles = boxes.map((rect) => rect.top + rect.height / 2);
    return {
      controls: controls.length,
      oneRow: Math.max(...middles) - Math.min(...middles) <= 1,
      inside: boxes.every((rect) => rect.left >= box.left && rect.right <= box.right + 0.5),
      textLines: controls.slice(1).map(lines),
      cut: controls.slice(1).some((control) => control.scrollWidth > control.clientWidth),
      formScrolls: form.scrollWidth > form.clientWidth,
      pageScrolls: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    };
  });
}

/** The newest launch as if every card it found had been seen before. */
async function bringNothingNew(page: Page): Promise<void> {
  await page.route(/\/api\/runs\?stage=collect/, async (route) => {
    const response = await route.fetch();
    const body = await response.json();
    for (const run of body.items[0].runs) {
      Object.assign(run.counters, { new: 0, titleRejected: 0, merged: 0, fetched: 0 });
    }
    await route.fulfill({ response, json: body });
  });
}

test.describe('The start of a run', () => {
  test.beforeEach(async ({ page }) => {
    await page.route('**/api/sources', async (route) => {
      const response = await route.fetch();
      const [first, ...rest] = await response.json();
      const long = {
        ...first,
        enabled: true,
        adapter: true,
        badge: { ...first.badge, name: LONG_SOURCE },
      };
      await route.fulfill({ response, json: [long, ...rest] });
    });
  });

  for (const language of ['en', 'ru', 'de'] as const) {
    for (const width of [320, 390, 900, 1920]) {
      test(`stands in one row at ${width}px, ${language}`, async ({ page }) => {
        await page.setViewportSize({ width, height: 844 });
        await speaking(page, language);
        await page.goto('/collect/runs');
        const select = page.locator('app-runs-page form select');
        await select.selectOption({ index: 1 });
        await expect(select.locator('option:checked')).toContainText(LONG_SOURCE);

        expect(await startFormLayout(page)).toEqual({
          controls: 3,
          oneRow: true,
          inside: true,
          textLines: [1, 1],
          cut: false,
          formScrolls: false,
          pageScrolls: false,
        });
      });
    }
  }
});

/** The runs `E2eRuns` stores include a LinkedIn run stopped after “too many requests” to every attempt. */
test.describe('Collect, runs', () => {
  test.beforeEach(async ({ request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
  });

  test('a throttled run says once what stopped it, with the fix', async ({ page }) => {
    await page.goto('/collect/runs');

    const row = page.locator('app-runs-page app-run-list li.row').filter({ hasText: '6 new' });
    await expect(row.locator('app-status-icon .st')).toHaveClass(/\bwarn\b/);
    await expect(row.locator('.sub')).toHaveText('6 new');

    await row.locator('.runrow').click();
    const pane = page.locator('app-runs-page [pane]');
    await expect(pane.locator('app-attention li')).toHaveCount(1);
    await expect(pane.locator('app-attention li .text')).toHaveText(
      'LinkedIn stopped: the site answered “too many requests” to every attempt of one request.',
    );
    await expect(pane.getByRole('link', { name: 'Source settings' })).toHaveAttribute(
      'href',
      '/settings/sources',
    );
    await expectAccessible(page, 'app-runs-page');
  });

  test('a start says what its card check did and why it stopped', async ({ page }) => {
    await page.goto('/collect/runs');
    const pane = page.locator('app-runs-page [pane]');

    await expect(pane.locator('.card-checks dd')).toHaveText([
      'jobs.ch',
      '22',
      '6',
      '3',
      '1',
      'claude-haiku-4-5',
      '1k in, 100 out',
      '$0.02',
    ]);
    await expect(pane.locator('app-attention li')).toContainText([
      'jobs.ch: the card check reached its limit of time for one run.',
    ]);
  });

  test('a start that brought nothing new says that all it found is known', async ({ page }) => {
    await bringNothingNew(page);
    await page.goto('/collect/runs');

    const row = page.locator('app-runs-page app-run-list li.is-current');
    await expect(row.locator('.sub')).toHaveText('all 141 already known');
    const rows = page.locator('app-runs-page [pane] tbody tr');
    await expect(rows.locator('.known')).toHaveText([
      'all 124 already known',
      'all 17 already known',
    ]);
    await expect(rows.first().locator('app-status-icon .st')).toHaveClass(/\bok\b/);
    await expectAccessible(page, 'app-runs-page');
  });

  test('a start of two sources has their total and shows its zeros', async ({ page }) => {
    await page.goto('/collect/runs');

    const pane = page.locator('app-runs-page [pane]');
    await expect(pane.locator('thead th')).toHaveText([
      'Source',
      'Found',
      'New',
      'Filtered',
      'Merged',
      'Fully loaded',
      'Requests',
    ]);
    await expect(pane.locator('tbody tr').last().locator('td')).toHaveText([
      'Total',
      '141',
      '35',
      '10',
      '0',
      '33',
      '48',
    ]);
  });
});

test.describe('Collect on a phone', () => {
  test.use({ viewport: PHONE });

  for (const [view, ready] of [
    ['runs', 'app-run-list li'],
    ['raw', 'app-data-table tbody tr'],
    ['duplicates', 'app-duplicate-list ol.rows > li'],
  ] as const) {
    test(`moves nothing once its reads answer: ${view}`, async ({ page, request }) => {
      expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
      await page.goto(`/collect/${view}`);
      await expect(page.locator(ready).first()).toBeVisible();

      const shifts = await layoutShifts(page);
      expect(shiftScore(shifts), shifts.join('\n')).toBeLessThan(0.005);
    });
  }

  for (const language of ['en', 'ru', 'de'] as const) {
    test(`the view tabs are 40px tall and all on the screen, ${language}`, async ({ page }) => {
      await speaking(page, language);
      await page.goto('/collect/duplicates');
      const tabs = page.locator('app-collect-page app-screen-nav');
      await expect(tabs.locator('.tab')).toHaveCount(3);

      expect(await lowControls(tabs)).toEqual([]);
      expect(await scrollsSideways(tabs.locator('.tab').first())).toBe(false);
    });
  }

  test('the link to all new vacancies of a run is 40px tall', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    // The stored runs brought no vacancies of their own, so the new ones of a run are those of the worker's data.
    await page.route('**/api/vacancies?*launchId=*', async (route) => {
      const url = new URL(route.request().url());
      url.searchParams.delete('launchId');
      await route.fulfill({ response: await route.fetch({ url: url.href }) });
    });
    await page.goto('/collect/runs');
    const row = page.locator('app-run-list li.row').filter({ hasText: '6 new' });
    await row.locator('.runrow').click();

    const link = page.locator('app-runs-page').getByRole('link', { name: /^All \d+$/ });
    await expect(link).toBeVisible();
    expect((await link.boundingBox())?.height).toBeGreaterThanOrEqual(40);
  });

  test('raw vacancies show their status without scrolling the table sideways', async ({ page }) => {
    await page.goto('/collect/raw');
    const table = page.locator('app-raw-page app-data-table');
    await expect(table.locator('tbody tr').first()).toBeVisible();

    const overflow = await table
      .locator('.dt-wrap')
      .evaluate((wrap) => wrap.scrollWidth - wrap.clientWidth);
    expect(overflow).toBe(0);
    await expect(table.locator('tbody tr').first().locator('app-pill')).toBeInViewport();
    expect(
      await table
        .locator('app-who .role')
        .evaluateAll((roles) => Math.min(...roles.map((role) => role.clientWidth))),
    ).toBeGreaterThanOrEqual(120);
  });

  test('a run opens under its row with its sources as lines of numbers', async ({
    page,
    request,
  }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    await page.goto('/collect/runs');

    const current = page.locator('app-run-list li.is-current');
    await expect(current.locator('.details h2')).toBeVisible();
    await expect(current.locator('.by-source-lines li')).toHaveCount(3);
    await expect(current.locator('.by-source-lines li').last()).toContainText('found 141');
    await expectAccessible(page, 'app-runs-page');
  });
});

test.describe('Collect on a phone, dark', () => {
  test.use({ viewport: PHONE, colorScheme: 'dark' });

  test('says under each source that all it found is known', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    await bringNothingNew(page);
    await page.goto('/collect/runs');

    const current = page.locator('app-runs-page app-run-list li.is-current');
    await expect(current.locator('.sub')).toHaveText('all 141 already known');
    await expect(current.locator('.by-source-lines li .known')).toHaveText([
      'all 124 already known',
      'all 17 already known',
    ]);
    await expectAccessible(page, 'app-runs-page');
  });
});

test.describe('Collect without the sources', () => {
  test.use({ viewport: PHONE, colorScheme: 'dark' });

  test('each view says so once and Retry draws it', async ({ page }) => {
    for (const view of ['runs', 'raw', 'duplicates']) {
      await page.route('**/api/sources', (route) => route.fulfill({ status: 500, body: '' }));
      await page.goto(`/collect/${view}`);

      const problem = page.locator('app-load-problem');
      await expect(problem).toHaveCount(1);
      await expectAccessible(page, 'app-collect-page');

      await page.unroute('**/api/sources');
      await problem.getByRole('button', { name: 'Retry' }).click();
      await expect(problem).toHaveCount(0);
    }
  });
});

test.describe('The clock of a going start', () => {
  let answers: number;

  test.beforeEach(async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    answers = 0;
    // The newest start and its first source are still going; each answer has found more.
    await page.route(/\/api\/runs\?stage=collect/, async (route) => {
      const response = await route.fetch();
      const json = await response.json();
      const [newest] = json.items;
      newest.status = 'running';
      newest.finishedAt = null;
      newest.runs[0].status = 'running';
      newest.runs[0].counters.found = 500 + ++answers;
      await route.fulfill({ response, json });
    });
  });

  test.afterEach(async ({ page }) => {
    await page.unrouteAll({ behavior: 'ignoreErrors' });
  });

  /** When the turn of each clock began: in the list of starts and in the table of sources. */
  function turnsSince(page: Page) {
    return page
      .locator('app-runs-page .st.run .hand')
      .evaluateAll((hands) => hands.map((hand) => hand.getAnimations()[0]?.startTime ?? null));
  }

  test('turns, and goes on turning over the polls', async ({ page }) => {
    await page.goto('/collect/runs');
    const found = page.locator('app-runs-page [pane] tbody tr').first().locator('td').nth(1);
    await expect(page.locator('app-runs-page .st.run .hand')).toHaveCount(2);
    await expect.poll(() => turnsSince(page)).not.toContain(null);
    const before = await turnsSince(page);
    const seen = answers;

    await expect.poll(() => answers).toBeGreaterThan(seen);
    await expect(found).toHaveText(String(500 + answers));

    expect(await turnsSince(page)).toEqual(before);
    const others = page.locator('app-runs-page .st:not(.run)');
    await expect(others.first()).toBeVisible();
    expect(
      await others.evaluateAll((icons) =>
        icons.flatMap((icon) => icon.getAnimations({ subtree: true })),
      ),
    ).toEqual([]);
  });

  test('stands still with reduced motion', async ({ page }) => {
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.goto('/collect/runs');

    await expect(page.locator('app-runs-page .st.run .hand')).toHaveCount(2);
    expect(await turnsSince(page)).toEqual([null, null]);
  });
});

/** The attempts of a run as the API lists them, newest first: `count` searches, page by page. */
function attempts(count: number) {
  return Array.from({ length: count }, (_, index) => {
    const n = count - index;
    return {
      n,
      endpoint: 'search',
      target: `page=${n}`,
      search: { keywords: 'Java', location: 'Zurich', page: n },
      attempt: 1,
      sentAt: new Date(Date.parse('2026-11-13T06:00:00Z') + n * 4000).toISOString(),
      ms: 640,
      status: 200,
      outcome: 'ok',
      retryAfter: null,
      found: 10,
      fabric: null,
      pop: null,
      setCookieNames: [],
    };
  });
}

test.describe('The requests of a source', () => {
  const REQUESTS = /\/api\/runs\/[^/]+\/requests/;
  const LONG_QUERY = 'Senior Java Engineer, Spring Boot and Kotlin';
  /** The height of a row of three lines with its padding. */
  const THREE_LINES = 84;
  const ENDED = { status: 'ok', finishedAt: '2026-11-13T07:00:00Z', next: null };

  const requestsDialog = (page: Page) => page.getByRole('dialog', { name: 'Requests to LinkedIn' });
  const sourceName = (page: Page) => page.locator('app-runs-page button.source-name').first();

  async function storeWaitingRun(request: APIRequestContext): Promise<void> {
    expect((await request.post(`${SERVER}/e2e/waiting-run`)).ok()).toBe(true);
  }

  async function open(page: Page): Promise<Locator> {
    await page.goto('/collect/runs');
    await sourceName(page).click();
    await expect(requestsDialog(page).locator('li').first()).toBeVisible();
    return requestsDialog(page);
  }

  test.afterEach(async ({ page }) => {
    await page.unrouteAll({ behavior: 'ignoreErrors' });
  });

  test('open by the keyboard, say what the run waits for and stay over a reload', async ({
    page,
    request,
  }) => {
    await storeWaitingRun(request);
    await page.goto('/collect/runs');
    await sourceName(page).focus();
    await page.keyboard.press('Enter');

    const dialog = requestsDialog(page);
    await expect(dialog.locator('.wait')).toContainText(
      /^Pause of 2 min: LinkedIn answered “too many requests”\. Attempt 3 at \d\d:\d\d:\d\d, in (1 min )?\d+ s/,
    );
    await expect(dialog.locator('li .asked')).toHaveText([
      'Java, Zurich, page 2',
      'Java, Zurich, page 2',
      'Java, Zurich, page 1',
    ]);
    await expect(dialog.locator('app-pill')).toHaveText([
      'Too many requests',
      'Too many requests',
      'OK',
    ]);
    await expect(dialog.locator('li').last()).toContainText('HTTP 200');
    await expect(dialog.locator('li').last()).toContainText('10 cards');

    await expect(page).toHaveURL(/requests=[0-9a-f]+/);
    await page.reload();
    await expect(dialog.locator('li')).toHaveCount(3);

    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(sourceName(page)).toBeFocused();
    await expect(page).not.toHaveURL(/requests=/);
  });

  test('follow the run until it ends, then keep the list and ask no more', async ({
    page,
    request,
  }) => {
    await storeWaitingRun(request);
    let reads = 0;
    let ended = false;
    await page.route(REQUESTS, async (route) => {
      reads++;
      const response = await route.fetch();
      const json = await response.json();
      await route.fulfill({ response, json: ended ? { ...json, ...ENDED } : json });
    });
    const dialog = await open(page);
    await expect.poll(() => reads).toBeGreaterThan(2);

    ended = true;

    await expect(dialog.locator('.wait')).toHaveCount(0);
    await expect(dialog.locator('li')).toHaveCount(3);
    const last = reads;
    await page.waitForTimeout(3000);
    expect(reads).toBe(last);
  });

  test('keep the row being read and the focus while new ones come in', async ({
    page,
    request,
  }) => {
    await storeWaitingRun(request);
    let total = 150;
    await page.route(REQUESTS, async (route) => {
      const asked = Number(new URL(route.request().url()).searchParams.get('page'));
      const response = await route.fetch();
      const json = await response.json();
      const items = attempts(++total).slice(asked * 100, (asked + 1) * 100);
      await route.fulfill({
        response,
        json: { ...json, requests: { items, page: asked, size: 100, total } },
      });
    });
    const dialog = await open(page);
    const list = dialog.getByRole('region', { name: 'Requests, newest first' });
    const row = dialog
      .locator('li')
      .filter({ has: page.locator('.page', { hasText: /page 120$/ }) });
    await list.focus();
    await row.evaluate((element) =>
      element.parentElement!.parentElement!.scrollTo(0, (element as HTMLElement).offsetTop - 7),
    );
    const before = (await row.boundingBox())!.y;
    const seen = total;

    await expect(dialog.locator('li').first()).toContainText(`page ${seen + 2}`);

    expect(Math.abs((await row.boundingBox())!.y - before)).toBeLessThanOrEqual(1);
    await expect(list).toBeFocused();

    await dialog.getByRole('button', { name: 'Next' }).click();
    await expect(dialog.locator('li').last()).toContainText(/page 1(?!\d)/);
    await expect(list).toBeFocused();
  });

  test('of an earlier run say that they were not recorded', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    await page.goto('/collect/runs');
    await sourceName(page).click();

    await expect(page.locator('app-run-requests-dialog')).toContainText(
      'The requests of this run were not recorded.',
    );
    await expectAccessible(page, 'app-run-requests-dialog');
  });

  test('of a run the server does not know say so', async ({ page }) => {
    await page.goto('/collect/runs?requests=000000000000000000000000');

    await expect(page.getByRole('dialog')).toContainText('There is no such run.');
    await expectAccessible(page, 'app-run-requests-dialog');
  });

  test('say that the read failed, and Retry shows them', async ({ page, request }) => {
    await storeWaitingRun(request);
    await page.route(REQUESTS, (route) => route.fulfill({ status: 500, body: '' }));
    await page.goto('/collect/runs');
    await sourceName(page).click();
    const dialog = requestsDialog(page);
    await expect(dialog.locator('app-load-problem')).toBeVisible();
    await expectAccessible(page, 'app-run-requests-dialog');

    await page.unroute(REQUESTS);
    await dialog.getByRole('button', { name: 'Retry' }).click();

    await expect(dialog.locator('li')).toHaveCount(3);
    await expect(dialog.getByRole('button', { name: 'Close' })).toBeFocused();
  });

  for (const language of ['en', 'ru', 'de'] as const) {
    for (const width of [390, 360]) {
      test(`say in full what was asked at ${width}px, ${language}`, async ({ page, request }) => {
        await page.setViewportSize({ width, height: PHONE.height });
        await speaking(page, language);
        await storeWaitingRun(request);
        await page.route(REQUESTS, async (route) => {
          const response = await route.fetch();
          const json = await response.json();
          const [long] = json.requests.items;
          long.retryAfter = '120';
          long.search = { keywords: LONG_QUERY, location: 'Zurich', page: 128 };
          await route.fulfill({ response, json });
        });
        await page.goto('/collect/runs');
        expect((await sourceName(page).boundingBox())?.height).toBeGreaterThanOrEqual(40);
        await sourceName(page).click();
        const dialog = page.locator('app-run-requests-dialog');
        const rows = dialog.locator('li');
        await expect(rows).toHaveCount(3);

        await expect(rows.nth(0).locator('.what')).toHaveText(`${LONG_QUERY}, Zurich`);
        await expect(rows.nth(1).locator('.what')).toHaveText('Java, Zurich');
        for (const row of await rows.all()) {
          await expectReadsInFull(row.locator('.what'));
          await expectWithin(row, '.what, .page, app-pill, .facts span');
        }
        expect((await rows.nth(1).boundingBox())!.height).toBeLessThanOrEqual(THREE_LINES);
        expect(await scrollsSideways(rows.first())).toBe(false);
        expect(await lowControls(dialog)).toEqual([]);
      });
    }
  }

  for (const language of ['en', 'ru', 'de'] as const) {
    for (const viewport of [PHONE, { width: 1440, height: 900 }]) {
      test(`keep the list still while the pause counts down at ${viewport.width}px, ${language}`, async ({
        page,
        request,
      }) => {
        await page.setViewportSize(viewport);
        await speaking(page, language);
        await storeWaitingRun(request);
        await page.route(REQUESTS, async (route) => {
          const response = await route.fetch();
          const json = await response.json();
          json.next = { ...json.next, pauseSeconds: 155, secondsLeft: 61 };
          await route.fulfill({ response, json });
        });
        await page.goto('/collect/runs');
        await sourceName(page).click();
        const dialog = page.locator('app-run-requests-dialog');
        const left = dialog.locator('.left');
        const list = dialog.locator('.list');
        await expect(left).toBeVisible();
        const top = (await list.boundingBox())!.y;

        await expect(left).toContainText(/\D5\d\D*$/);

        expect((await list.boundingBox())!.y).toBe(top);
        expect(await scrollsSideways(dialog.locator('.wait'))).toBe(false);
      });
    }
  }

  for (const look of [
    { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
    { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
    { name: 'phone', colorScheme: 'light', viewport: PHONE },
    { name: 'phone-dark', colorScheme: 'dark', viewport: PHONE },
  ] as const) {
    test.describe(look.name, () => {
      test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

      test('look as agreed while the run goes and once it ended', async ({ page, request }) => {
        await storeWaitingRun(request);
        let ended = false;
        await page.route(REQUESTS, async (route) => {
          const response = await route.fetch();
          const json = await response.json();
          json.next = { ...json.next, at: '2026-11-13T13:03:20Z', secondsLeft: 96 };
          json.requests.items.forEach((item: { n: number; sentAt: string }) => {
            item.sentAt = `2026-11-13T13:00:0${item.n}Z`;
          });
          await route.fulfill({ response, json: ended ? { ...json, ...ENDED } : json });
        });
        const dialog = await open(page);
        await expectAccessible(page, 'app-run-requests-dialog');
        await expect(dialog).toHaveScreenshot(`requests-running-${look.name}.png`, {
          mask: await dayMasks(page, { 'app-run-requests-dialog .left': 120 }),
        });

        ended = true;
        await expect(dialog.locator('.wait')).toHaveCount(0);
        await expectAccessible(page, 'app-run-requests-dialog');
        await expect(dialog).toHaveScreenshot(`requests-ended-${look.name}.png`);
      });
    });
  }
});

type Collection = 'running' | 'stopping' | 'stopped';

/**
 * The newest seeded start, the scheduled one of jobs.ch and swissdevjobs, as a collection that runs, that was asked
 * to stop, or that ended so: jobs.ch under way, swissdevjobs stopped before its first request. The press of Stop
 * moves it from the first to the second, as the server does.
 */
async function collection(page: Page, state: Collection): Promise<void> {
  await page.route(/\/api\/runs\?stage=collect/, async (route) => {
    const response = await route.fetch();
    const json = await response.json();
    const [newest] = json.items;
    const first = newest.runs.find((run: { source: string }) => run.source === 'jobsch');
    const second = newest.runs.find((run: { source: string }) => run.source === 'swissdevjobs');
    if (state === 'stopped') {
      first.marks = ['stopped'];
      second.marks = ['skipped', 'stopped'];
      second.counters = Object.fromEntries(Object.keys(second.counters).map((key) => [key, 0]));
    } else {
      newest.status = 'running';
      newest.finishedAt = null;
      newest.stopRequested = state === 'stopping';
      for (const run of newest.runs) {
        run.status = 'running';
        run.finishedAt = null;
        run.stopRequested = state === 'stopping';
        run.marks = [];
      }
    }
    await route.fulfill({ response, json });
  });
  await page.route('**/api/pipeline', async (route) => {
    const response = await route.fetch();
    const json = await response.json();
    if (state !== 'stopped') {
      json.collect.running = true;
      json.collect.launchId = 'e2e-scheduled';
      json.collect.stopping = state === 'stopping';
    }
    await route.fulfill({ response, json });
  });
  await page.route('**/api/runs/launches/*/stop', async (route) => {
    state = 'stopping';
    await route.fulfill({ status: 202, json: {} });
  });
}

test.describe('A collection the user stops', () => {
  test.beforeEach(async ({ request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
  });

  test.afterEach(async ({ page }) => {
    await page.unrouteAll({ behavior: 'ignoreErrors' });
  });

  const BUTTON = { running: 'Stop', stopping: 'Stopping…', stopped: 'Collect now' };
  const TOLD = { running: 'Running', stopping: 'Running', stopped: 'Stopped by you' };
  const form = (page: Page) => page.locator('app-runs-page .listcol form');
  const NOTE = 'The request under way is finished; everything found so far stays.';
  const bubble = (page: Page) => page.locator('.tip-bubble');
  const listTop = async (page: Page) =>
    (await page.locator('app-runs-page app-run-list').boundingBox())!.y;

  test('is asked once from the keyboard and is still stopping after a reload', async ({ page }) => {
    await collection(page, 'running');
    await page.goto('/collect/runs');
    const stop = form(page).getByRole('button', { name: 'Stop', exact: true });
    await stop.focus();
    await expectStructure(form(page), 'runs-form-running.aria.yml');
    const top = await listTop(page);

    await page.keyboard.press('Enter');

    const stopping = form(page).getByRole('button', { name: 'Stopping…' });
    await expect(stopping).toHaveAttribute('aria-disabled', 'true');
    await expect(stopping).toBeFocused();
    await expect(bubble(page)).toHaveText(NOTE);
    await expect(stopping).toHaveAccessibleDescription(NOTE);
    expect(await listTop(page)).toBe(top);
    await expectStructure(form(page), 'runs-form-stopping.aria.yml');
    await expectAccessible(page, 'app-runs-page');

    await page.reload();

    await expect(stopping).toHaveAttribute('aria-disabled', 'true');
    await expect(stopping).toHaveAccessibleDescription(NOTE);
    await stopping.focus();
    await expect(bubble(page)).toHaveText(NOTE);
  });

  for (const path of ['/digest', '/collect/runs']) {
    test(`is stopped from the stage strip of ${path}`, async ({ page }) => {
      await collection(page, 'running');
      await page.goto(path);
      const button = page.locator('li.stage[data-stage="collect"] button.run').first();
      await expect(button).toHaveAccessibleName('Stop');

      await button.focus();
      await page.keyboard.press('Enter');

      await expect(button).toHaveAttribute('aria-disabled', 'true');
      await expect(button).toBeFocused();
    });
  }

  test('is told as stopped by the user, not as a problem', async ({ page }) => {
    await collection(page, 'stopped');
    await page.goto('/collect/runs');

    const current = page.locator('app-run-list li.is-current');
    await expect(current.locator('.st').first()).toContainText('Stopped by you');
    await expect(current).not.toContainText('skipped');
    const sources = page.locator('app-runs-page [pane] tbody');
    await expect(sources).toContainText('Stopped by you');
    await expect(sources).not.toContainText('skipped');
    await expect(form(page).getByRole('button', { name: 'Collect now' })).toBeVisible();
    await expectStructure(page.locator('app-run-list li.is-current'), 'runs-stopped.aria.yml');
  });

  for (const language of ['ru', 'de'] as const) {
    for (const width of [320, 390]) {
      test(`shows Stopping in full at ${width}px, ${language}`, async ({ page }) => {
        await page.setViewportSize({ width, height: PHONE.height });
        await speaking(page, language);
        await collection(page, 'stopping');
        await page.goto('/collect/runs');
        const button = form(page).locator('button[type="submit"]');
        await expect(button).toHaveAttribute('aria-disabled', 'true');

        await expectReadsInFull(button);
        expect((await button.boundingBox())!.height).toBeGreaterThanOrEqual(40);
        await expectWithin(form(page), 'button, select');
        expect(await scrollsSideways(page.locator('app-runs-page'))).toBe(false);
      });
    }
  }

  for (const look of [
    { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
    { name: 'phone-dark', colorScheme: 'dark', viewport: PHONE },
  ] as const) {
    test.describe(look.name, () => {
      test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

      for (const state of ['running', 'stopping', 'stopped'] as const) {
        test(`looks as agreed while ${state}`, async ({ page }) => {
          await page.clock.setFixedTime(A_WEEK_AFTER_THE_RUNS);
          await collection(page, state);
          await page.goto('/collect/runs');
          await expect(
            form(page).getByRole('button', { name: BUTTON[state], exact: true }),
          ).toBeVisible();
          await expect(page.locator('app-run-list li.is-current .st').first()).toContainText(
            TOLD[state],
          );
          await expectAccessible(page, 'app-collect-page');

          await expect(page).toHaveScreenshot(`collection-${state}-${look.name}.png`);
        });
      }
    });
  }
});
