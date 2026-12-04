import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  FRIDAY_13_NOV_ZURICH,
  LONG_ROLE,
  ReviewScreen,
  SERVER,
  test,
} from './fixtures';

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

/** Switches the interface to `language` on Settings → Language, as a user does. */
async function speak(page: Page, language: 'ru' | 'de'): Promise<void> {
  await open(page);
  await page.locator(`app-language-page input[value=${language}]`).check();
  await expect(page.locator('html')).toHaveAttribute('lang', language);
}

async function openVacancy(page: Page): Promise<void> {
  const found = await page.request.get(`${SERVER}/api/vacancies?q=Settlement`);
  const items = ((await found.json()) as { items: { id: string; role: string }[] }).items;
  const id = items.find((item) => item.role === LONG_ROLE)?.id;
  expect(id).toBeDefined();
  await page.goto(`/vacancy/${id}`);
  await expect(page.locator('app-vacancy-page h2')).toHaveText(LONG_ROLE);
  await expect(page.locator('app-company-card li').first()).toBeVisible();
}

/** The start of the line under the title of Digest once the runs are read. */
const LAST_COLLECTION = { ru: 'Последний сбор', de: 'Letzte Sammlung' } as const;

for (const language of ['ru', 'de'] as const) {
  test.describe(`screens, ${language}`, () => {
    test.use(LOOKS.light);

    test('Digest looks as agreed', async ({ page, request }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await speak(page, language);
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expect(page.getByText(LAST_COLLECTION[language])).toBeVisible();
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`digest-${language}-light.png`);
      await expectAccessible(page, 'app-digest-page');
    });

    test('Review with its pane looks as agreed', async ({ page }) => {
      await speak(page, language);
      const review = new ReviewScreen(page);
      await page.goto('/review?list=green');
      await expect(review.current).toBeVisible();
      await expect(review.pane).toContainText('Own the architecture of the settlement services');
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`review-${language}-light.png`);
      await expectAccessible(page, 'app-review-page');
    });

    test('Vacancy looks as agreed', async ({ page }) => {
      await speak(page, language);
      await openVacancy(page);
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`vacancy-${language}-light.png`);
      await expectAccessible(page, 'app-vacancy-page');
    });
  });

  test.describe(`screens, ${language}, phone`, () => {
    test.use({ colorScheme: 'dark', viewport: { width: 390, height: 844 } });

    test('Review looks as agreed', async ({ page }) => {
      await speak(page, language);
      const review = new ReviewScreen(page);
      await page.goto('/review?list=green');
      await expect(review.current).toBeVisible();
      await page.waitForLoadState('networkidle');

      await expect(page).toHaveScreenshot(`review-${language}-phone-dark.png`, {
        mask: [page.locator('app-red-flag')],
      });
      await expectAccessible(page, 'app-review-page');
    });
  });
}

/** Every screen by its address and the element of its page; Vacancy opens the first vacancy of Collect. */
const ALL_SCREENS: readonly (readonly [string, string])[] = [
  ['/digest', 'app-digest-page'],
  ['/collect/runs', 'app-runs-page'],
  ['/collect/raw', 'app-raw-page'],
  ['/collect/duplicates', 'app-duplicates-page'],
  ['/evaluate', 'app-evaluate-page'],
  ['/review', 'app-review-page'],
  ['/prepare', 'app-prepare-page'],
  ['/applied', 'app-applied-page'],
  ['/companies', 'app-companies-page'],
  ['/settings/proposals', 'app-proposals-page'],
  ['/settings/criteria', 'app-criteria-page'],
  ['/settings/sources', 'app-sources-page'],
  ['/settings/title-rules', 'app-title-rules-page'],
  ['/settings/schedule', 'app-schedule-page'],
  ['/settings/places', 'app-places-page'],
  ['/settings/export', 'app-export-page'],
  ['/settings/language', 'app-language-page'],
];

for (const language of ['ru', 'de'] as const) {
  test.describe(`every screen, ${language}`, () => {
    for (const [address, host] of ALL_SCREENS) {
      test(`${address} passes axe`, async ({ page }) => {
        await speak(page, language);
        await page.goto(address);
        await expect(page.locator(`${host} h2`).first()).toBeVisible();
        await page.waitForLoadState('networkidle');

        await expect(page.locator('html')).toHaveAttribute('lang', language);
        await expectAccessible(page, 'body');
      });
    }

    test('Vacancy passes axe', async ({ page }) => {
      await speak(page, language);
      await openVacancy(page);
      await page.waitForLoadState('networkidle');

      await expect(page.locator('html')).toHaveAttribute('lang', language);
      await expectAccessible(page, 'body');
    });
  });
}
