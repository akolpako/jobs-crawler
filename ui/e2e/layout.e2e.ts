import { type Page } from '@playwright/test';
import { expect, expectBubble, expectWithin, LONG_REASON, test } from './fixtures';

const SCREENS = [
  '/digest',
  '/collect/runs',
  '/collect/raw',
  '/collect/duplicates',
  '/evaluate?view=filtered',
  '/evaluate?view=rated',
  '/evaluate?view=waiting',
  '/evaluate?view=runs',
  '/review',
  '/prepare',
  '/applied',
  '/companies',
  '/settings/criteria',
  '/settings/sources',
  '/settings/schedule',
  '/settings/title-rules',
];

/** Opens `path` and waits for the heading of its screen. */
async function openScreen(page: Page, path: string): Promise<void> {
  await page.goto(path);
  await expect(page.getByRole('heading', { level: 2 }).first()).toBeVisible();
}

/** How far the page reaches past its window: sideways or downwards. */
function pageOverflow(page: Page, axis: 'x' | 'y'): Promise<number> {
  return page.evaluate((along) => {
    const root = document.documentElement;
    return along === 'x'
      ? root.scrollWidth - root.clientWidth
      : root.scrollHeight - root.clientHeight;
  }, axis);
}

test.describe('Layout on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('no screen scrolls sideways', async ({ page }) => {
    test.setTimeout(90_000);
    for (const path of SCREENS) {
      await openScreen(page, path);
      expect.soft(await pageOverflow(page, 'x'), `${path} scrolls sideways`).toBe(0);
    }
  });
});

const STAGE_SCREENS = ['/collect/runs', '/evaluate', '/review', '/prepare', '/applied'];

/** The stages of the strip on `path` that stand outside the window. */
async function stagesOutside(page: Page, path: string): Promise<(string | null)[]> {
  await page.goto(path);
  const stages = page.locator('app-pipeline li.stage');
  await expect.soft(stages, `${path} shows five stages`).toHaveCount(5);
  return stages.evaluateAll((items) =>
    items
      .filter((item) => {
        const box = item.getBoundingClientRect();
        return box.left < 0 || box.right > window.innerWidth;
      })
      .map((item) => item.getAttribute('data-stage')),
  );
}

test.describe('Pipeline strip on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('every stage screen shows all five stages and the name of the open one', async ({
    page,
  }) => {
    test.setTimeout(60_000);
    for (const path of STAGE_SCREENS) {
      expect.soft(await stagesOutside(page, path), `${path}: stages outside`).toEqual([]);
      await expect
        .soft(page.locator('app-pipeline li.stage.current .word'), `${path}: open stage named`)
        .toBeVisible();
      await expect
        .soft(
          page.locator('app-pipeline li.stage:not(.current) .word').first(),
          `${path}: others hidden`,
        )
        .toHaveCSS('width', '1px');
      expect
        .soft(await lowestStageLink(page), `${path}: stage links a finger high`)
        .toBeGreaterThanOrEqual(40);
    }
  });
});

/** The height of the lowest link of the strip, in pixels. */
function lowestStageLink(page: Page): Promise<number> {
  return page
    .locator('app-pipeline li.stage > a:not(.run)')
    .evaluateAll((links) => Math.min(...links.map((link) => link.getBoundingClientRect().height)));
}

test.describe('Layout on a desktop', () => {
  test.use({ viewport: { width: 1600, height: 900 } });

  test('every screen scrolls inside its sheet, not the whole page', async ({ page }) => {
    test.setTimeout(90_000);
    for (const path of SCREENS) {
      await openScreen(page, path);
      expect.soft(await pageOverflow(page, 'y'), `${path} scrolls the whole page`).toBe(0);
    }
  });
});

test.describe('Raw vacancies at 1024px', () => {
  test.use({ viewport: { width: 1024, height: 768 } });

  test('show the status and the matched word without scrolling the table', async ({ page }) => {
    await page.goto('/collect/raw');
    await expect(page.locator('app-data-table tbody tr').first()).toBeVisible();

    const overflow = await page
      .locator('app-data-table .dt-wrap')
      .evaluate((table) => table.scrollWidth - table.clientWidth);
    expect(overflow).toBe(0);
  });
});

const DIGEST_WIDTHS = [390, 1024, 1180, 1440];

/** Opens Digest at `width` and measures how far its sheet scrolls sideways, once the long reason is in its block. */
async function digestAt(page: Page, width: number): Promise<number> {
  await page.setViewportSize({ width, height: 900 });
  await page.goto('/digest');
  const reasons = page
    .locator('.box')
    .filter({ has: page.getByRole('heading', { name: /Why you reject/ }) });
  const label = reasons.locator('.lab', { hasText: LONG_REASON });
  // A scroll closes a bubble, and the event of the scroll a hover makes would arrive after the bubble opened.
  await label.scrollIntoViewIfNeeded();
  await test.step(`Digest at ${width}px: bubble`, () => expectBubble(label, LONG_REASON));
  await test.step(`Digest at ${width}px: reason inside its block`, () =>
    expectWithin(reasons, '.lab, .track, .val'));
  return page
    .locator('app-digest-page .sheet')
    .evaluate((sheet) => sheet.scrollWidth - sheet.clientWidth);
}

test.describe('Digest', () => {
  test('keeps a long reject reason, its bar and its count inside the block at every width', async ({
    page,
  }) => {
    for (const width of DIGEST_WIDTHS) {
      expect.soft(await digestAt(page, width), `Digest at ${width}px scrolls sideways`).toBe(0);
    }
  });
});
