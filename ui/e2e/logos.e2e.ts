import { type Locator } from '@playwright/test';
import { expect, test } from './fixtures';

/** The avatar of the raw vacancies of `company`: the first row of the company in the table. */
function avatarOf(table: Locator, company: string): Locator {
  return table
    .locator('tbody tr')
    .filter({ has: table.page().locator('.where', { hasText: company }) })
    .first()
    .locator('app-company-avatar .avatar');
}

test.describe('company logos', () => {
  test('stand where the initials stood and leave the initials to companies without one', async ({
    page,
  }) => {
    await page.goto('/collect/raw');
    const table = page.locator('app-raw-page app-data-table');

    const logo = avatarOf(table, 'Helvetic Payments AG').locator('img');
    await expect(logo).toHaveAttribute('src', /\/api\/companies\/[0-9a-f]{24}\/logo$/);
    await expect.poll(() => logo.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(128);
    await expect(avatarOf(table, 'Aare Data AG')).toHaveText('AD');
  });

  test.describe('in the dark theme', () => {
    test.use({ colorScheme: 'dark' });

    test('keep their white plate', async ({ page }) => {
      await page.goto('/collect/raw');
      const plate = avatarOf(
        page.locator('app-raw-page app-data-table'),
        'Lakeside Consulting GmbH',
      );

      await expect(plate.locator('img')).toBeVisible();
      await expect(plate).toHaveCSS('background-color', 'rgb(255, 255, 255)');
    });
  });

  test('fall back to the initials when the picture does not load', async ({ page }) => {
    await page.route('**/api/companies/*/logo', (route) => route.fulfill({ status: 503 }));
    await page.goto('/collect/raw');

    await expect(
      avatarOf(page.locator('app-raw-page app-data-table'), 'Helvetic Payments AG'),
    ).toHaveText('HP');
  });

  test('show in the head of the company and of the vacancy', async ({ page }) => {
    await page.goto('/companies');
    await page.locator('app-companies-page [list] tr', { hasText: 'Helvetic Payments AG' }).click();

    await expect(page.locator('app-companies-page [pane] .pane-head img')).toBeVisible();
    await page.locator('app-companies-page [pane] app-data-table a').first().click();
    await expect(page.locator('app-vacancy-page app-company-avatar img')).toBeVisible();
  });
});
