import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  layoutShifts,
  lowControls,
  scrollsSideways,
  SERVER,
  shiftScore,
  speaking,
  test,
} from './fixtures';

const PHONE = { width: 390, height: 844 };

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

/** The runs `E2eRuns` stores include a LinkedIn run the site stopped with its check three times in a row. */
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
      'LinkedIn stopped: the site showed its check every time.',
    );
    await expect(pane.getByRole('link', { name: 'Source settings' })).toHaveAttribute(
      'href',
      '/settings/sources',
    );
    await expectAccessible(page, 'app-runs-page');
  });

  test('a start of two sources has their total and leaves zeros empty', async ({ page }) => {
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
      '',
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
