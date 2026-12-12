import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectRunsRead,
  expectStructure,
  FRIDAY_13_NOV_ZURICH,
  SERVER,
  test,
} from './fixtures';

/**
 * Digest: its look with the bubble of a funnel branch opened by the keyboard, in each look, and the structure of its
 * sheet, no fact left to a native tooltip, the sources of a busy day whole on a phone, a failed read and a database
 * where nothing was found yet.
 */

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Digest, ${look}`, () => {
    test.use(options);

    test('opens the bubble of a funnel branch from the keyboard as agreed', async ({
      page,
      request,
    }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expectRunsRead(page);
      if (look === 'light') {
        await expectStructure(page.locator('app-digest-page app-sheet'), 'digest-sheet.aria.yml');
      }
      const branch = page.locator('app-funnel g[role=img]', { has: page.locator('path.exit') });

      await branch.first().focus();

      const bubble = page.locator('.tip-bubble');
      await expect(bubble).toBeVisible();
      await expect(bubble).toHaveText((await branch.first().getAttribute('aria-label')) ?? '');
      await expect(page).toHaveScreenshot(`digest-funnel-bubble-${look}.png`);
      await expectAccessible(page, 'app-digest-page, .tip-bubble');
      await expect(page.locator('app-digest-page [title]')).toHaveCount(0);
    });
  });
}

for (const language of ['en', 'ru', 'de'] as const) {
  test.describe(`Digest, phone, every source busy, ${language}`, () => {
    test.use(LOOKS.phone);

    test('shows every row of the sources whole and does not scroll sideways', async ({
      page,
      request,
    }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await request.post(`${SERVER}/e2e/runs`);
      await speaking(page, language);
      await everySourceBusy(page);
      await page.goto('/digest');
      await expectRunsRead(page, language);
      const table = page.locator('app-digest-page app-data-table .dt-wrap');

      await expect(table.locator('tbody tr')).toHaveCount(4);
      await expect(table.getByText('212 / 400')).toHaveCount(4);
      expect(await table.evaluate((wrap) => wrap.scrollWidth - wrap.clientWidth)).toBe(0);
      expect(await sidewaysScroll(page)).toBe(0);
      await expect(table).toHaveScreenshot(`digest-sources-busy-phone-${language}.png`);
    });
  });
}

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Digest, ${look}, the server not reachable`, () => {
    test.use(options);

    test('says so in one problem row with Retry and claims no empty box', async ({ page }) => {
      await page.route(DIGEST_READS, (route) => route.abort());
      await page.goto('/digest');
      const problem = page.locator('app-digest-page app-load-problem [role=alert]');

      await expect(problem).toHaveText(/The server is not reachable\.\s*Retry/);
      await expect(page.locator('app-digest-page .cols > .box')).toHaveCount(0);
      await expect(page).toHaveScreenshot(`digest-unreachable-${look}.png`);
      await expectAccessible(page, 'app-digest-page');

      await page.unroute(DIGEST_READS);
      await problem.getByRole('button', { name: 'Retry' }).click();

      await expect(problem).toHaveCount(0);
      await expect(page.locator('app-digest-page .cols > .box')).toHaveCount(4);
    });

    test('before anything is found prints no zero', async ({ page }) => {
      await nothingFound(page);
      await page.goto('/digest');
      const funnel = page.locator('app-digest-page app-funnel');

      await expect(funnel).toHaveText('Nothing found yet.');
      await expect(page.locator('app-digest-page .cols')).not.toContainText(/\b0\b/);
      await expect(page).toHaveScreenshot(`digest-nothing-found-${look}.png`);
      await expectAccessible(page, 'app-digest-page');
    });
  });
}

/** The reads of the Digest's own boxes; the shell keeps its settings. */
const DIGEST_READS = /\/api\/(pipeline|stats|sources|runs)(\?.*)?$/;

/** The interface in `language`, as if the settings said so; nothing is saved. */
async function speaking(page: Page, language: 'en' | 'ru' | 'de'): Promise<void> {
  await page.route('**/api/settings', async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, json: { ...(await response.json()), language } });
  });
}

/** Every source of the seed collects and has sent 212 of its 400 requests today. */
async function everySourceBusy(page: Page): Promise<void> {
  await page.route('**/api/sources', async (route) => {
    const response = await route.fetch();
    const sources: { limits: object }[] = await response.json();
    await route.fulfill({
      response,
      json: sources.map((source) => ({
        ...source,
        enabled: true,
        requestsToday: 212,
        limits: { ...source.limits, requestsPerDay: 400 },
      })),
    });
  });
}

/** A database where no collection found anything: the funnel of zeros, no reasons, no source enabled. */
async function nothingFound(page: Page): Promise<void> {
  await page.route('**/api/pipeline', async (route) => {
    const response = await route.fetch();
    const pipeline: { funnel: { branches: object[] }[] } = await response.json();
    await route.fulfill({
      response,
      json: {
        ...pipeline,
        attention: [],
        funnel: pipeline.funnel.map((step) => ({
          ...step,
          count: 0,
          branches: step.branches.map((branch) => ({ ...branch, count: 0 })),
        })),
      },
    });
  });
  await page.route('**/api/stats?*', async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, json: { ...(await response.json()), rejectReasons: [] } });
  });
  await page.route('**/api/sources', (route) => route.fulfill({ json: [] }));
}

function sidewaysScroll(page: Page): Promise<number> {
  return page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
}
