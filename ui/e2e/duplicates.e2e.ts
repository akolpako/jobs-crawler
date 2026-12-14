import { type APIRequestContext, type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  FRIDAY_13_NOV_ZURICH,
  LONG_ROLE,
  lowControls,
  scrollsSideways,
  SERVER,
  stored,
  test,
} from './fixtures';

const MERGED_ROLE = 'Staff Software Engineer, Payments Settlement';

/** The id of the vacancy of `E2eData` with this role. */
async function idOf(request: APIRequestContext, role: string): Promise<string> {
  const response = await request.get(`${SERVER}/api/vacancies?q=${encodeURIComponent(role)}`);
  const found = (await response.json()).items.find((item: { role: string }) => item.role === role);
  expect(found).toBeDefined();
  return found.id;
}

async function openDuplicates(page: Page): Promise<void> {
  await page.goto('/collect/duplicates');
  await expect(page.locator('app-duplicate-list ol.rows > li')).toHaveCount(2);
}

test.describe('Duplicates', () => {
  test('lists the pairs by their last decision and explains the selected one', async ({ page }) => {
    await openDuplicates(page);

    const rows = page.locator('app-duplicate-list ol.rows > li');
    await expect(rows.nth(0).locator('app-pill')).toHaveText('Not a duplicate');
    await expect(rows.nth(1).locator('app-pill')).toHaveText('Merged');
    await rows.nth(1).click();

    const pane = page.locator('[pane]');
    await expect(pane.locator('h2')).toContainText(MERGED_ROLE);
    await expect(pane.locator('.screen-head app-pill')).toHaveText('Merged');
    await expect(pane.locator('.actions button')).toHaveText(['Compare…', 'Split']);
    await expect(pane.locator('app-posting-box')).toHaveCount(2);
    await expect(pane.locator('app-timeline li').first()).toContainText(
      'System: merged. Text 95% contained, from 90% it merges.',
    );
    await expectAccessible(page, 'app-duplicates-page');
  });

  test('counts every filter and narrows the pairs by a verdict', async ({ page }) => {
    await openDuplicates(page);

    await expect(page.locator('app-toolbar .seg button')).toHaveText([
      /^\s*All\s*2\s*$/,
      /^\s*Merged\s*1\s*$/,
      /^\s*Possible duplicate\s*$/,
    ]);
    await expect(page.locator('app-toolbar select option')).toContainText(['Not a duplicate (1)']);

    await page.getByRole('button', { name: /^Possible/ }).click();

    await expect(page.locator('app-empty-state')).toContainText('No pairs here');
  });

  test('compares the two texts in a dialog that Back closes', async ({ page }) => {
    await openDuplicates(page);
    await page.locator('app-duplicate-list ol.rows > li').nth(1).click();

    await page.getByRole('button', { name: 'Compare…' }).click();

    const dialog = page.getByRole('dialog', { name: 'Compare' });
    await expect(dialog).toBeVisible();
    await expect(page).toHaveURL(/compare=/);
    await expect(dialog.locator('.cmp-text .skipped').first()).toContainText('Seniority level');
    await expectAccessible(page, 'dialog.cmp');
    await page.goBack();
    await expect(dialog).toBeHidden();
    await expect(page).not.toHaveURL(/compare=/);
    await page.getByRole('button', { name: 'Compare…' }).click();
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(page).not.toHaveURL(/compare=/);
  });

  test('gives the verdict segments and the other verdicts the whole width of a phone', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await openDuplicates(page);
    const toolbar = page.locator('app-duplicates-page app-toolbar .toolbar');

    const whole = (await toolbar.boundingBox())?.width;
    expect((await toolbar.locator('.seg').boundingBox())?.width).toBe(whole);
    expect((await toolbar.locator('select').boundingBox())?.width).toBe(whole);
    expect(await lowControls(toolbar)).toEqual([]);
    expect(await scrollsSideways(toolbar)).toBe(false);
  });

  test('shows one text at a time on a phone', async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await openDuplicates(page);
    await page.locator('app-duplicate-list ol.rows > li').nth(1).click();
    await page.getByRole('button', { name: 'Compare…' }).click();

    const columns = page.locator('dialog.cmp .cmp-col');
    await expect(columns.nth(0)).toBeVisible();
    await expect(columns.nth(1)).toBeHidden();
    await page.getByRole('tab').nth(1).click();
    await expect(columns.nth(1)).toBeVisible();
    await expect(columns.nth(0)).toBeHidden();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`says on a phone that the texts could not be read, ${theme} theme`, async ({ page }) => {
      await page.emulateMedia({ colorScheme: theme });
      await page.setViewportSize({ width: 390, height: 844 });
      await openDuplicates(page);
      await page.locator('app-duplicate-list ol.rows > li').nth(1).click();
      await page.route('**/api/vacancies/*/compare/*', (route) =>
        route.fulfill({ status: 500, body: '' }),
      );

      await page.getByRole('button', { name: 'Compare…' }).click();

      const dialog = page.getByRole('dialog', { name: 'Compare' });
      const problem = dialog.locator('app-load-problem');
      await expect(problem).toBeVisible();
      await expectAccessible(page, 'dialog.cmp');
      expect(await lowControls(dialog)).toEqual([]);
      expect(await scrollsSideways(problem)).toBe(false);

      await page.unroute('**/api/vacancies/*/compare/*');
      await problem.getByRole('button', { name: 'Retry' }).click();
      await expect(dialog.locator('.cmp-text').first()).toBeVisible();
      await expect(problem).toHaveCount(0);
    });
  }
});

test.describe('Similar postings', () => {
  test('opens the menu with r on the vacancy and goes to the merged posting', async ({
    page,
    request,
  }) => {
    await page.goto(`/vacancy/${await idOf(request, LONG_ROLE)}`);
    await expect(page.locator('.rel-btn')).toContainText('1 similar');

    await page.keyboard.press('r');

    const menu = page.getByRole('menu', { name: 'Similar postings' });
    await expect(menu).toBeVisible();
    await expect(menu.locator('.rel-sec')).toHaveText(['Merged into this']);
    await expectAccessible(page, '.rel-menu');
    await page.keyboard.press('Enter');
    await expect(page.locator('.merged-note')).toContainText(`Merged into ${LONG_ROLE}`);
  });

  test('splits a merged posting off on the Vacancy screen', async ({ page, request }) => {
    const id = await idOf(request, MERGED_ROLE);
    await page.goto(`/vacancy/${id}`);

    await page.locator('.merged-note').getByRole('button', { name: 'Split' }).click();

    await expect(page.locator('.merged-note')).toBeHidden();
    expect((await stored(request, id)).status).toBe('fetched');
  });
});

for (const theme of ['light', 'dark'] as const) {
  test.describe(`Duplicates, ${theme} theme`, () => {
    test.use({ colorScheme: theme });

    test('look as agreed', async ({ page }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await openDuplicates(page);
      await page.locator('app-duplicate-list ol.rows > li').nth(1).click();
      await expect(page.locator('[pane] app-timeline li')).toHaveCount(1);

      await expect(page).toHaveScreenshot(`duplicates-${theme}.png`);
      await page.getByRole('button', { name: 'Compare…' }).click();
      const dialog = page.getByRole('dialog', { name: 'Compare' });
      await expect(dialog.getByRole('button', { name: 'Split' })).toBeEnabled();
      await expect(page).toHaveScreenshot(`compare-${theme}.png`);
    });
  });
}
