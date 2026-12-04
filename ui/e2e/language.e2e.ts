import { type Page } from '@playwright/test';
import { expect, expectAccessible, test } from './fixtures';

/** Settings → Language and the switch of the language of the interface. */
async function open(page: Page): Promise<void> {
  await page.goto('/settings/language');
  await expect(page.locator('app-language-page input[type=radio]').first()).toBeEnabled();
}

function radio(page: Page, name: RegExp) {
  return page.getByRole('radio', { name });
}

test.describe('Settings, language', () => {
  test('a pick redraws the interface at once and stays after a reload', async ({ page }) => {
    await open(page);
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await page.evaluate(() => document.body.setAttribute('data-loaded-once', ''));

    await radio(page, /^Русский/).check();

    await expect(page.getByRole('heading', { level: 2 })).toHaveText('Язык');
    await expect(page.locator('html')).toHaveAttribute('lang', 'ru');
    await expect(page.getByRole('link', { name: 'Настройки' })).toBeVisible();
    await expect(page.locator('app-settings-page nav')).toContainText('Общие');
    await expect(page.locator('body')).toHaveAttribute('data-loaded-once', '');
    await expect(radio(page, /^English · Английский/)).not.toBeChecked();
    await expect(radio(page, /^Русский/)).toBeChecked();

    await page.reload();

    await expect(page.getByRole('heading', { level: 2 })).toHaveText('Язык');
    await expect(page.locator('html')).toHaveAttribute('lang', 'ru');
    await expect(page).toHaveTitle('Язык · Настройки · jobs-crawler');
    await expectAccessible(page, 'app-language-page');

    await radio(page, /^English/).check();

    await expect(page.getByRole('heading', { level: 2 })).toHaveText('Language');
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  });

  test('the strip and the rail follow the language on every screen', async ({ page }) => {
    await open(page);
    await radio(page, /^Deutsch/).check();
    await expect(page.locator('html')).toHaveAttribute('lang', 'de');

    await page.goto('/review');

    await expect(page.getByRole('list', { name: 'Pipeline' })).toContainText('Sichten');
    await expect(page.getByRole('navigation', { name: 'Hauptmenü' })).toBeVisible();
    await expect(page).toHaveTitle('Sichten · jobs-crawler');
  });

  test('starts in English without settings and says there is nothing to pick', async ({ page }) => {
    await page.route('**/api/settings', (route) =>
      route.fulfill({
        status: 404,
        contentType: 'application/problem+json',
        body: JSON.stringify({ status: 404, title: 'Not Found', detail: 'No settings.' }),
      }),
    );
    await page.goto('/settings/language');

    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await expect(page.getByText('Nothing to choose yet: there are no settings.')).toBeVisible();
    await expect(radio(page, /^English/)).toBeDisabled();
    await expectAccessible(page, 'app-language-page');
  });

  test('starts in English when the settings do not load and offers Retry', async ({ page }) => {
    await page.route('**/api/settings', (route) => route.abort());
    await page.goto('/settings/language');

    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await expect(page.getByRole('alert')).toContainText('The server is not reachable.');
    await expect(page.getByRole('button', { name: 'Retry' })).toBeVisible();
    await expectAccessible(page, 'app-language-page');
  });
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`language, ${look}`, () => {
    test.use(options);

    test('looks as agreed', async ({ page }) => {
      await open(page);
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`language-${look}.png`, { fullPage: look === 'phone' });
      await expectAccessible(page, 'app-language-page');
    });
  });
}

for (const language of ['ru', 'de'] as const) {
  test.describe(`language, ${language}`, () => {
    test.use(LOOKS.light);

    test('looks as agreed', async ({ page }) => {
      await open(page);
      await page.locator(`app-language-page input[value=${language}]`).check();
      await expect(page.locator('html')).toHaveAttribute('lang', language);
      await expect(page.locator('app-language-page input').first()).toBeEnabled();
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`language-${language}-light.png`, {
        mask: [page.locator('app-language-page .message')],
      });
      await expectAccessible(page, 'app-language-page');
    });
  });
}
