import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, expectStructure, SERVER, test } from './fixtures';

/**
 * Onboarding on a database without settings, sources and criteria, as on a new installation (`/e2e/reset-empty`).
 * The next test's reset brings the data of `E2eData` back.
 */

async function emptyDatabase(request: APIRequestContext): Promise<void> {
  const response = await request.post(`${SERVER}/e2e/reset-empty`);
  expect(response.status()).toBe(204);
}

async function open(page: Page): Promise<void> {
  await page.goto('/');
  await expect(page).toHaveURL(/\/onboarding$/);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
}

/** The configuration of `E2eData`, exported while the database still has it. */
async function exportedConfiguration(request: APIRequestContext) {
  const answer = await request.get(`${SERVER}/api/export?scope=config`);
  expect(answer.status()).toBe(200);
  return { name: 'jobs-config.zip', mimeType: 'application/zip', buffer: await answer.body() };
}

test.describe('Onboarding', () => {
  test('a database with settings opens the app, not Onboarding', async ({ page }) => {
    await page.goto('/onboarding');

    await expect(page).toHaveURL(/\/digest$/);
  });

  test('pages 1 and 2 with the keyboard, and the draft after a reload', async ({
    page,
    request,
  }) => {
    await emptyDatabase(request);
    await open(page);
    await expect(page).toHaveTitle('Getting started · jobs-crawler');
    await expect(page.locator('app-rail')).toHaveCount(0);

    await page.getByRole('radio', { name: /English/ }).focus();
    await page.keyboard.press('ArrowRight');
    await expect(page.getByRole('radio', { name: /Deutsch/ })).toBeChecked();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(/Willkommen bei jobs-crawler/);
    await expect(page.locator('html')).toHaveAttribute('lang', 'de');

    await page.getByRole('button', { name: 'Weiter' }).focus();
    await page.keyboard.press('Enter');
    const country = page.getByRole('heading', { level: 1, name: 'Wo suchen Sie Arbeit?' });
    await expect(country).toBeFocused();
    await expect(page.getByRole('radio', { name: /Schweiz/ })).toBeChecked();
    await expect(page.locator('[aria-live=polite]').last()).toHaveText('Schritt 2 von 10: Land');

    await page.reload();
    await expect(country).toBeVisible();
    await expect(page.getByRole('status')).toContainText(
      'Es geht dort weiter, wo Sie aufgehört haben',
    );

    await page.getByRole('button', { name: 'Zurück' }).focus();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('radio', { name: /Deutsch/ })).toBeChecked();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  });

  test('imports a configuration from page 1 and opens Digest', async ({ page, request }) => {
    const archive = await exportedConfiguration(request);
    await emptyDatabase(request);
    await open(page);

    await page.locator('#import input[type=file]').setInputFiles(archive);
    const preview = page.locator('app-import-preview');
    await expect(preview.locator('.kind')).toContainText('Configuration');
    await expectAccessible(page, 'app-onboarding-page');
    await preview.getByRole('button', { name: 'Import the configuration…' }).click();
    await page
      .getByRole('alertdialog', { name: 'Import the configuration?' })
      .getByRole('button', { name: 'Import the configuration' })
      .click();

    await expect(page).toHaveURL(/\/digest$/);
    await expect(page.locator('app-rail')).toBeVisible();
    expect((await request.get(`${SERVER}/api/onboarding`).then((r) => r.json())).needed).toBe(
      false,
    );
    expect(
      await page.evaluate(() => localStorage.getItem('jobs-crawler.onboarding.v1')),
    ).toBeNull();
  });

  test('page 1 has the structure agreed', async ({ page, request }) => {
    await emptyDatabase(request);
    await open(page);

    await expectStructure(page.locator('app-onboarding-page'), 'onboarding-language.aria.yml');
  });
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Onboarding, ${look}`, () => {
    test.use({ ...options, reducedMotion: 'reduce' });

    test('pages 1 and 2 look as agreed and pass axe', async ({ page, request }) => {
      await emptyDatabase(request);
      await open(page);
      await expectAccessible(page, 'app-onboarding-page');
      await expect(page).toHaveScreenshot(`onboarding-1-${look}.png`, { fullPage: true });

      await page.getByRole('button', { name: 'Next' }).click();
      await expect(
        page.getByRole('heading', { level: 1, name: 'Where are you looking for work?' }),
      ).toBeFocused();
      await expectAccessible(page, 'app-onboarding-page');
      await expect(page).toHaveScreenshot(`onboarding-2-${look}.png`, { fullPage: true });
    });
  });
}
