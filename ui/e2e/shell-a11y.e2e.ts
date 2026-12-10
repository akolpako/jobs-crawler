import { type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, ReviewScreen, SERVER, test } from './fixtures';

const PHONE = { width: 390, height: 844 } as const;

/** The levels of the headings inside `area`, in the order of the page. */
function headingLevels(area: Locator): Promise<number[]> {
  return area.evaluate((root) =>
    [...root.querySelectorAll('h1, h2, h3, h4, h5, h6')].map((h) => Number(h.tagName[1])),
  );
}

/** Each heading is at most one level below the one before it. */
function skippedLevels(levels: number[]): string[] {
  return levels
    .slice(1)
    .flatMap((level, i) => (level > levels[i] + 1 ? [`h${levels[i]} → h${level}`] : []));
}

/** How far the page reaches past its window sideways. */
function sidewaysOverflow(page: Page): Promise<number> {
  return page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
}

test.describe('Shell', () => {
  test('the first Tab reaches a link that moves the focus into the main landmark', async ({
    page,
  }) => {
    await page.goto('/collect/runs');
    await expect(page.getByRole('main').getByRole('heading', { level: 2 }).first()).toBeVisible();

    await page.keyboard.press('Tab');
    const skip = page.getByRole('link', { name: 'Skip to content' });
    await expect(skip).toBeFocused();
    await expect(skip).toBeInViewport();
    await page.keyboard.press('Enter');

    await expect(page.getByRole('main')).toBeFocused();
    await expect(page).toHaveURL(/\/collect\/runs$/);
  });

  test.describe('on a phone', () => {
    test.use({ viewport: PHONE });

    test('keeps the title of the screen for a screen reader', async ({ page }) => {
      await page.goto('/collect/runs');

      await expect(page.getByRole('heading', { level: 1, name: 'Collect' })).toBeAttached();
      await expect(page.getByRole('heading', { level: 1 })).toHaveCSS('height', '1px');
    });

    test('gives the start button of the strip a 40px press', async ({ page }) => {
      await page.goto('/evaluate');
      const button = page.locator('app-pipeline li.stage .run:not(.off)').first();
      await expect(button).toBeVisible();

      const press = await button.evaluate((run) => {
        const box = run.getBoundingClientRect();
        const x = box.left + box.width / 2;
        const y = box.top + box.height / 2;
        const reaches = (dx: number, dy: number) =>
          document.elementFromPoint(x + dx, y + dy)?.closest('.run') === run;
        return { width: box.width, below: reaches(0, 18), above: reaches(0, -18) };
      });

      expect(press).toEqual({ width: 20, below: true, above: true });
    });

    test('Digest does not scroll sideways with the stages of a run', async ({ page, request }) => {
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expect(page.locator('.stage-facts').getByText(/last run/)).toBeVisible();

      expect(await sidewaysOverflow(page)).toBe(0);
    });

    test('the Repeat choices of the schedule wrap inside the window', async ({ page }) => {
      await page.goto('/settings/schedule');
      const buttons = page.locator('.repeat .seg button');
      await expect(buttons.first()).toBeVisible();

      const outside = await buttons.evaluateAll(
        (items) => items.filter((b) => b.getBoundingClientRect().right > window.innerWidth).length,
      );

      expect(outside).toBe(0);
      expect(await sidewaysOverflow(page)).toBe(0);
    });
  });

  test('the Other menu of Review rings the focused list', async ({ page }) => {
    await page.setViewportSize({ width: 1024, height: 900 });
    const review = new ReviewScreen(page);
    await review.open();
    await review.other.focus();
    await page.keyboard.press('Enter');
    const item = review.menu.getByRole('menuitemradio').first();

    await item.focus();

    await expect(item).toHaveCSS('outline-style', 'solid');
    await expect(item).toHaveCSS('outline-width', '2px');
  });
});

test.describe('Digest while the pipeline loads', () => {
  test('keeps the place of the tiles and the blocks, so the table below does not move', async ({
    page,
  }) => {
    let release: () => void = () => undefined;
    const held = new Promise<void>((resolve) => (release = resolve));
    await page.route('**/api/pipeline', async (route) => {
      await held;
      await route.continue();
    });
    await page.goto('/digest');
    const below = page.locator('app-digest-page section:has(app-data-table)');
    await expect(below).toBeVisible();
    await expect(page.locator('app-digest-page .waiting')).toHaveCount(2);
    const before = (await below.boundingBox())!.y;

    release();
    await expect(page.locator('app-digest-page .waiting')).toHaveCount(0);

    expect(Math.abs((await below.boundingBox())!.y - before)).toBeLessThan(1);
  });
});

test.describe('Collect keeps its lists in the address', () => {
  test('Raw: the segment and the search survive a reload and Back', async ({ page }) => {
    await page.goto('/collect/raw');
    await page.getByRole('button', { name: /Dropped by title/ }).click();
    await page.getByRole('searchbox').fill('java');
    await expect(page).toHaveURL(/view=title/);
    await expect(page).toHaveURL(/q=java/);

    await page.reload();

    await expect(page.getByRole('button', { name: /Dropped by title/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.getByRole('searchbox')).toHaveValue('java');
    await page.goto('/digest');
    await page.goBack();
    await expect(page.getByRole('searchbox')).toHaveValue('java');
  });

  test('Runs: the picked start survives a reload and Back', async ({ page, request }) => {
    await request.post(`${SERVER}/e2e/runs`);
    await page.goto('/collect/runs');
    const rows = page.locator('app-run-list button');
    await rows.nth(1).click();
    await expect(page).toHaveURL(/launch=/);
    const title = await page.locator('[pane] h2').textContent();

    await page.reload();

    await expect(rows.nth(1)).toHaveAttribute('aria-pressed', 'true');
    await expect(page.locator('[pane] h2')).toHaveText(title!);
    await page.goto('/digest');
    await page.goBack();
    await expect(rows.nth(1)).toHaveAttribute('aria-pressed', 'true');
  });
});

test.describe('Headings', () => {
  test('the pane of a run skips no level and passes the accessibility checks', async ({
    page,
    request,
  }) => {
    await request.post(`${SERVER}/e2e/runs`);
    await page.goto('/collect/runs');
    await expect(page.locator('[pane] h2')).toBeVisible();

    expect(skippedLevels(await headingLevels(page.locator('app-runs-page')))).toEqual([]);
    await expectAccessible(page, 'app-runs-page');
  });

  test('the pane of a pair skips no level and passes the accessibility checks', async ({
    page,
  }) => {
    await page.goto('/collect/duplicates');
    await expect(page.locator('[pane] h2')).toBeVisible();

    expect(skippedLevels(await headingLevels(page.locator('app-duplicates-page [pane]')))).toEqual(
      [],
    );
    await expectAccessible(page, 'app-duplicates-page');
  });
});
