import { expect, expectWithin, LONG_REASON, test } from './fixtures';

const SCREENS = [
  '/digest',
  '/collect/runs',
  '/collect/raw',
  '/evaluate',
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

test.describe('Layout on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  for (const path of SCREENS) {
    test(`${path} does not scroll sideways`, async ({ page }) => {
      await page.goto(path);
      await page.waitForLoadState('networkidle');

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
    });
  }
});

const STAGE_SCREENS = ['/collect/runs', '/evaluate', '/review', '/prepare', '/applied'];

test.describe('Pipeline strip on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  for (const path of STAGE_SCREENS) {
    test(`${path} shows all five stages and the name of the open one`, async ({ page }) => {
      await page.goto(path);
      const stages = page.locator('app-pipeline li.stage');
      await expect(stages).toHaveCount(5);

      const outside = await stages.evaluateAll((items) =>
        items
          .filter((item) => {
            const box = item.getBoundingClientRect();
            return box.left < 0 || box.right > window.innerWidth;
          })
          .map((item) => item.getAttribute('data-stage')),
      );
      expect(outside).toEqual([]);
      await expect(page.locator('app-pipeline li.stage.current .word')).toBeVisible();
      await expect(page.locator('app-pipeline li.stage:not(.current) .word').first()).toHaveCSS(
        'width',
        '1px',
      );
    });
  }
});

test.describe('Layout on a desktop', () => {
  test.use({ viewport: { width: 1600, height: 900 } });

  for (const path of SCREENS) {
    test(`${path} scrolls inside its sheet, not the whole page`, async ({ page }) => {
      await page.goto(path);
      await page.waitForLoadState('networkidle');

      const overflow = await page.evaluate(
        () => document.documentElement.scrollHeight - document.documentElement.clientHeight,
      );
      expect(overflow).toBe(0);
    });
  }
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

for (const width of DIGEST_WIDTHS) {
  test.describe(`Digest at ${width}px`, () => {
    test.use({ viewport: { width, height: 900 } });

    test('keeps a long reject reason, its bar and its count inside the block', async ({ page }) => {
      await page.goto('/digest');
      const reasons = page
        .locator('.box')
        .filter({ has: page.getByRole('heading', { name: /Why you reject/ }) });
      const label = reasons.locator('.lab', { hasText: LONG_REASON });
      await expect(label).toHaveAttribute('title', LONG_REASON);

      await expectWithin(reasons, '.lab, .track, .val');
      const column = await page
        .locator('app-digest-page .sheet')
        .evaluate((sheet) => sheet.scrollWidth - sheet.clientWidth);
      expect(column).toBe(0);
    });
  });
}
