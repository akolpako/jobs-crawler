import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test, withoutBubble } from './fixtures';

/** The pages a search used, under the company brief: the first ones in view, the rest behind a line. */
async function openCompany(page: Page, request: APIRequestContext): Promise<void> {
  expect((await request.post(`${SERVER}/e2e/brief-sources`)).ok()).toBe(true);
  const companies: { id: string; name: string }[] = await (
    await request.get(`${SERVER}/api/companies`)
  ).json();
  const { id } = companies.find((company) => company.name === 'Helvetic Payments AG')!;
  await page.goto(`/companies?id=${id}`);
  await expect(page.locator('app-brief-sources')).toBeVisible();
}

const overflow = (page: Page) =>
  page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);

test.describe('Sources of a company brief', () => {
  for (const [width, colorScheme] of [
    [1440, 'light'],
    [390, 'dark'],
  ] as const) {
    test(`are links under the brief at ${width}px`, async ({ page, request }) => {
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      await openCompany(page, request);
      const sources = page.locator('app-brief-sources');

      const first = sources.getByRole('link', { name: 'Helvetic Payments' });
      await expect(first).toHaveAttribute('href', 'https://www.example.com/helvetic-payments');
      await expect(first).toHaveAttribute('target', '_blank');
      await expect(first).toHaveAttribute('rel', 'noopener noreferrer');
      await expect(sources.getByRole('link', { name: 'example.org' })).toBeVisible();
      await expect(sources.getByRole('link')).toHaveCount(3);
      await sources.scrollIntoViewIfNeeded();
      await withoutBubble(page);
      await expect(sources).toHaveScreenshot(`brief-sources-${width}.png`);

      await sources.getByText('17 more sources').click();

      await expect(sources.getByRole('link')).toHaveCount(20);
      expect(await overflow(page)).toBe(0);
      await expectAccessible(page, 'app-companies-page');
    });
  }
});
