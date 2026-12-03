import { type APIRequestContext } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/** The vacancy of Rheintal Mechatronik in `E2eData` whose site wrote `city`. */
async function vacancyIn(request: APIRequestContext, city: string): Promise<string> {
  const response = await request.get(`${SERVER}/api/vacancies?q=Rheintal`);
  const found = (await response.json()).items.find(
    (item: { city: string | null }) => item.city === city,
  );
  expect(found).toBeDefined();
  return found.id;
}

test.describe('Places of a vacancy', () => {
  test('names the place in the head and opens it in Settings → Places from the fact', async ({
    page,
    request,
  }) => {
    await page.goto(`/vacancy/${await vacancyIn(request, 'Cham')}`);
    await expect(page.locator('.pane-head p')).toHaveText('Rheintal Mechatronik AG, Cham');

    await page.getByRole('link', { name: 'Cham', exact: true }).click();

    await expect(page).toHaveURL(/\/settings\/places\?place=/);
    await expect(page.locator('.prow.is-current')).toContainText('Cham');
  });

  test('shows a spelling not recognised yet as the site wrote it', async ({ page, request }) => {
    await page.goto(`/vacancy/${await vacancyIn(request, 'Wabern bei Bern')}`);

    await expect(page.locator('app-fact-grid .unrec')).toHaveText('Wabern bei Bern');
    await expect(page.locator('app-fact-grid .tag')).toHaveText('unrecognized');
  });

  test('passes the accessibility checks with a remote place', async ({ page, request }) => {
    await page.goto(`/vacancy/${await vacancyIn(request, 'Remote')}`);
    await expect(page.locator('app-fact-grid app-place')).toHaveText('Remote');

    await expectAccessible(page, 'app-vacancy-page');
  });

  test('Raw vacancies show the place of each card', async ({ page }) => {
    await page.goto('/collect/raw');
    await page.getByRole('searchbox').fill('Rheintal');

    const cells = page.locator('app-data-table td app-place');
    await expect(cells).toHaveCount(4);
    expect((await cells.allInnerTexts()).sort()).toEqual([
      'Buchs',
      'Cham',
      'Remote',
      'Wabern bei Bern',
    ]);
  });
});
