import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/**
 * The vacancies the built-in evaluation skips: `E2eSkipped` stores a built-in run that gave up on two vacancies of the
 * filter batch, so the Digest names them and Evaluate → Skipped lists them until Evaluate again.
 */
async function skipTwo(request: APIRequestContext): Promise<void> {
  expect((await request.post(`${SERVER}/e2e/skipped`)).ok()).toBe(true);
}

function list(page: Page) {
  return page.getByRole('list', { name: 'Vacancies the built-in evaluation skips' });
}

test.describe('Skipped by the built-in evaluation', () => {
  test('leads from the Digest to the list and evaluates the vacancies again', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.goto('/digest');

    const line = page.locator('app-digest-page li.stage[data-stage="evaluate"] a.state');
    await expect(line).toHaveText('2 skipped');
    await expect(line).toHaveAttribute('title', /^The built-in evaluation skips 2 vacancies/);
    await line.click();

    await expect(page).toHaveURL(/\/evaluate\?view=skipped$/);
    await expect(list(page).getByRole('listitem')).toHaveCount(2);
    await expect(list(page)).toContainText(
      'The model gave no verdict for the hard rule level after two corrections',
    );
    await expect(list(page).getByRole('link', { name: 'Junior Java Developer' })).toHaveAttribute(
      'href',
      /^\/vacancy\//,
    );
    await expectAccessible(page, 'app-evaluate-page');

    await page.getByRole('button', { name: 'Evaluate again' }).click();

    await expect(page.getByRole('status')).toContainText(
      'The next built-in run takes these vacancies again.',
    );
    await expect(page.locator('app-empty-state')).toContainText('Nothing is skipped');
    await page.goto('/digest');
    const tile = page.locator('app-digest-page li.stage[data-stage="evaluate"]');
    await expect(tile.locator('.drop')).toContainText('filtered out');
    await expect(tile.locator('.state')).toHaveCount(0);
  });

  test('says nothing is skipped', async ({ page }) => {
    await page.goto('/evaluate?view=skipped');

    await expect(page.locator('app-empty-state')).toContainText('Nothing is skipped');
    await expect(page.getByRole('button', { name: 'Evaluate again' })).toHaveCount(0);
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('says when the list cannot be read', async ({ page }) => {
    await page.route('**/api/evaluation/skipped', (route) =>
      route.fulfill({ status: 503, body: '' }),
    );
    await page.goto('/evaluate?view=skipped');

    await expect(page.getByRole('alert')).toBeVisible();
  });

  test('says a run started meanwhile when the server refuses the reset', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.route('**/api/evaluation/skipped/reset', (route) =>
      route.fulfill({
        status: 409,
        contentType: 'application/problem+json',
        json: {
          type: 'about:blank',
          title: 'Conflict',
          status: 409,
          detail: 'A built-in run goes.',
          instance: '/api/evaluation/skipped/reset',
        },
      }),
    );
    await page.goto('/evaluate?view=skipped');

    await page.getByRole('button', { name: 'Evaluate again' }).click();

    await expect(page.getByRole('alert')).toHaveText(
      'A built-in run started meanwhile; reset once it has ended.',
    );
    await expect(list(page).getByRole('listitem')).toHaveCount(2);
  });
});

const LOOKS = {
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, use] of Object.entries(LOOKS)) {
  test.describe(`Skipped by the built-in evaluation, ${look}`, () => {
    test.use(use);

    test('the list looks as agreed and passes the accessibility checks', async ({
      page,
      request,
    }) => {
      await skipTwo(request);
      await page.goto('/evaluate?view=skipped');
      await expect(list(page).getByRole('listitem')).toHaveCount(2);

      await expect(page.locator('app-skipped-view')).toHaveScreenshot(`skipped-${look}.png`, {
        mask: [list(page).locator('.meta')],
      });
      await expectAccessible(page, 'app-evaluate-page');
    });
  });
}

test.describe('Skipped line of the Digest, dark theme at 390px', () => {
  test.use({ colorScheme: 'dark', viewport: { width: 390, height: 844 } });

  test('shows a short link under the Evaluate tile', async ({ page, request }) => {
    await skipTwo(request);
    await page.goto('/digest');

    const tile = page.locator('app-digest-page li.stage[data-stage="evaluate"]');
    await expect(tile.locator('a.state')).toHaveText('2 skipped');
    await expect(tile).toHaveScreenshot('digest-skipped-dark-phone.png');
  });
});
