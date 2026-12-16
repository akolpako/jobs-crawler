import { type APIRequestContext } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/**
 * The question before a live collection. The sources of the e2e data are off, so the question says no source sends
 * requests; it has no button that starts one, only Close.
 */
test.describe('Question before a collection', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/collect/runs');
    await expect(page.getByRole('heading', { name: 'Runs', exact: true })).toBeVisible();
  });

  async function runsStarted(request: APIRequestContext) {
    const runs = await (await request.get(`${SERVER}/api/runs?stage=collect&page=0`)).json();
    return runs.total as number;
  }

  test('asks before the play button collects and starts nothing on Close', async ({
    page,
    request,
  }) => {
    const before = await runsStarted(request);
    await page.locator('app-pipeline').getByRole('button', { name: 'Collect now' }).click();

    const question = page.getByRole('alertdialog', { name: 'No source sends requests now' });
    await expect(question).toBeVisible();
    await expect(question).toContainText('No source is enabled.');
    await expect(question.getByRole('button')).toHaveText(['Close']);
    await expect(question.getByRole('button', { name: 'Close' })).toBeFocused();
    await question.getByRole('button', { name: 'Close' }).click();

    await expect(question).toHaveCount(0);
    expect(await runsStarted(request)).toBe(before);
  });

  test('asks before Collect now on Runs and goes away with Esc', async ({ page, request }) => {
    const before = await runsStarted(request);
    await page.getByRole('form', { name: 'Collect now' }).getByRole('button').click();

    const question = page.getByRole('alertdialog');
    await expect(question).toBeVisible();
    await page.keyboard.press('Escape');

    await expect(question).toHaveCount(0);
    expect(await runsStarted(request)).toBe(before);
  });

  test('passes the accessibility checks while open, light and dark', async ({ page }) => {
    await page.locator('app-pipeline').getByRole('button', { name: 'Collect now' }).click();
    await expect(page.getByRole('alertdialog')).toBeVisible();

    await expectAccessible(page, 'app-confirm');
    await page.emulateMedia({ colorScheme: 'dark' });
    await expectAccessible(page, 'app-confirm');
    await page.keyboard.press('Escape');
  });
});
