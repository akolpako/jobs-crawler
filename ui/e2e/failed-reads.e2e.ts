import { type APIRequestContext, type Page } from '@playwright/test';

import { expect, expectAccessible, lowControls, SERVER, scrollsSideways, test } from './fixtures';

const PHONE = { width: 390, height: 844 };

/** The views that draw from the sources: what each is, its address and its host. */
const OF_SOURCES = [
  ['the runs', '/collect/runs', 'app-runs-page'],
  ['the raw vacancies', '/collect/raw', 'app-raw-page'],
  ['the duplicates', '/collect/duplicates', 'app-duplicates-page'],
  ['the filtered vacancies', '/evaluate?view=filtered', 'app-filtered-view'],
  ['the vacancies to evaluate', '/evaluate?view=waiting', 'app-waiting-view'],
  ['the rated vacancies', '/evaluate?view=rated', 'app-rated-view'],
] as const;

async function companyId(request: APIRequestContext): Promise<string> {
  const response = await request.get(`${SERVER}/api/companies`);
  const companies: { id: string; name: string }[] = await response.json();
  const found = companies.find((company) => company.name === 'Helvetic Payments AG');
  expect(found).toBeDefined();
  return found!.id;
}

/** Fails the reads of `address`, opens with `open`, checks the one problem row, then Retry draws the block. */
async function failsAndRecovers(
  page: Page,
  address: string | RegExp,
  host: string,
  open: () => Promise<unknown>,
): Promise<void> {
  await page.route(address, (route) => route.fulfill({ status: 500, body: '' }));
  await open();

  const problem = page.locator(`${host} app-load-problem`);
  await expect(problem).toHaveCount(1);
  await problem.scrollIntoViewIfNeeded();
  await expectAccessible(page, host);
  expect(await lowControls(problem)).toEqual([]);
  expect(await scrollsSideways(problem)).toBe(false);

  await page.unroute(address);
  await problem.getByRole('button', { name: 'Retry' }).click();
  await expect(problem).toHaveCount(0);
}

for (const theme of ['light', 'dark'] as const) {
  test.describe(`A failed read on a phone, ${theme} theme`, () => {
    test.use({ colorScheme: theme, viewport: PHONE });

    test('of the companies', async ({ page }) => {
      await failsAndRecovers(page, '**/api/companies', 'app-companies-page', () =>
        page.goto('/companies'),
      );
      await expect(
        page.locator('app-companies-page app-data-table tbody tr').first(),
      ).toBeVisible();
    });

    test('of the vacancies of a company', async ({ page, request }) => {
      const id = await companyId(request);
      await failsAndRecovers(page, /\/api\/vacancies\?companyId=/, 'app-companies-page', () =>
        page.goto(`/companies?id=${id}`),
      );
      await expect(page.locator('app-companies-page [pane] app-data-table tbody tr')).toHaveCount(
        2,
      );
    });

    test('of the company of a vacancy', async ({ page, request }) => {
      const id = await companyId(request);
      const response = await request.get(`${SERVER}/api/vacancies?companyId=${id}&page=0`);
      const [vacancy]: { id: string }[] = (await response.json()).items;
      await failsAndRecovers(page, `**/api/companies/${id}`, 'app-vacancy-page', () =>
        page.goto(`/vacancy/${vacancy.id}`),
      );
      await expect(page.locator('app-vacancy-page app-company-card')).toBeVisible();
    });

    test('of the CV above To apply', async ({ page }) => {
      await failsAndRecovers(page, '**/api/cv', 'app-prepare-page', () =>
        page.goto('/prepare?list=apply'),
      );
      await expect(page.getByRole('link', { name: 'Add CV' })).toBeVisible();
    });

    test('of the versions of the criteria', async ({ page }) => {
      await failsAndRecovers(page, '**/api/criteria/versions', 'app-criteria-page', () =>
        page.goto('/settings/criteria'),
      );
      await expect(page.locator('app-criteria-page app-criteria-part').first()).toBeVisible();
    });

    test('of the unrecognised spellings', async ({ page }) => {
      await failsAndRecovers(page, '**/api/places/unresolved', 'app-places-page', () =>
        page.goto('/settings/places'),
      );
      await expect(page.locator('app-places-page .page')).toBeVisible();
    });

    for (const [name, path, host] of OF_SOURCES) {
      test(`of the sources on ${name}`, async ({ page }) => {
        await failsAndRecovers(page, '**/api/sources', host, () => page.goto(path));
      });
    }
  });
}
