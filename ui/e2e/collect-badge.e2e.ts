import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, FRIDAY_13_NOV_ZURICH, SERVER, test } from './fixtures';

/**
 * The badge of the source a running collection asks, on the Collect picture of the Digest tile and of the strip: it
 * stays inside the tile, clear of the play button, as far from the right edge as from the bottom one.
 */

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

test.afterEach(async ({ page }) => {
  await page.unrouteAll({ behavior: 'ignoreErrors' });
});

const JOBS_CH = { name: 'jobs.ch', letter: 'J', color: '#0a66c2' };

async function openWhileCollecting(
  page: Page,
  request: APIRequestContext,
  path: string,
): Promise<void> {
  const answer = await request.get(`${SERVER}/api/pipeline`);
  expect(answer.ok()).toBe(true);
  const pipeline = await answer.json();
  pipeline.collect = {
    ...pipeline.collect,
    running: true,
    sources: [{ source: 'jobs-ch', badge: JOBS_CH }],
  };
  await page.route('**/api/pipeline', (route) => route.fulfill({ json: pipeline }));
  await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
  await page.goto(path);
  await expect(page.locator('.stage[data-stage="collect"] .src').first()).toBeVisible();
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
}

async function boxOf(element: Locator) {
  const box = await element.boundingBox();
  expect(box).not.toBeNull();
  return box!;
}

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`collect badge, ${look}`, () => {
    test.use(options);

    test('sits inside the tile clear of the play button', async ({ page, request }) => {
      await request.post(`${SERVER}/e2e/runs`);
      await openWhileCollecting(page, request, '/digest');
      const stage = page.locator('app-digest-page .stage.large[data-stage="collect"]');
      const tile = await boxOf(stage.locator('.tile'));
      const badge = await boxOf(stage.locator('.tile .src rect'));
      const play = await boxOf(stage.locator('.run'));
      const right = tile.x + tile.width - (badge.x + badge.width);
      const bottom = tile.y + tile.height - (badge.y + badge.height);

      expect(right).toBeGreaterThan(1);
      expect(bottom).toBeCloseTo(right, 0);
      expect(badge.x + badge.width <= play.x || badge.y + badge.height <= play.y).toBe(true);
      await expect(stage).toHaveScreenshot(`collect-badge-tile-${look}.png`);
      await expectAccessible(page, 'app-digest-page');
    });

    test('sits inside the strip picture', async ({ page, request }) => {
      await request.post(`${SERVER}/e2e/runs`);
      await openWhileCollecting(page, request, '/collect/runs');
      const tab = page.locator('.stage.strip[data-stage="collect"]').first();
      await expect(tab.locator('a')).toHaveAttribute('aria-current', 'page');
      const picture = await boxOf(tab.locator('svg.pic'));
      const badge = await boxOf(tab.locator('.src rect'));

      expect(badge.x + badge.width).toBeLessThanOrEqual(picture.x + picture.width);
      expect(badge.y + badge.height).toBeLessThanOrEqual(picture.y + picture.height);
      await expect(tab).toHaveScreenshot(`collect-badge-strip-${look}.png`);
    });
  });
}
