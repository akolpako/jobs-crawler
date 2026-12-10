import { type APIRequestContext, type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectStructure,
  FRIDAY_13_NOV_ZURICH,
  LONG_ROLE,
  SERVER,
  test,
} from './fixtures';

/**
 * The screens without a test of their look of their own: each in the light and the dark theme at 1440px and on a
 * phone, with the axe checks in each. The browser's clock stands on a day of the test data, so "today", "this week"
 * and the day of a run read the same on every day the tests run.
 */

type Look = 'light' | 'dark' | 'phone';

/** A screen as a test opens it, the looks it is shot in and the areas its ARIA snapshots read. */
interface Screen {
  name: string;
  host: string;
  looks: readonly Look[];
  open(page: Page, request: APIRequestContext): Promise<void>;
  /** The selector of each area by its name. */
  areas: Readonly<Record<string, string>>;
}

async function idOf(request: APIRequestContext, path: string, name: string): Promise<string> {
  const response = await request.get(`${SERVER}${path}`);
  expect(response.ok()).toBe(true);
  const body = await response.json();
  const items: { id: string; role?: string; name?: string }[] = body.items ?? body;
  const found = items.find((item) => item.role === name || item.name === name);
  expect(found, `${name} in ${path}`).toBeDefined();
  return found!.id;
}

const SCREENS: Screen[] = [
  {
    name: 'digest',
    looks: ['light', 'dark', 'phone'],
    host: 'app-digest-page',
    async open(page, request) {
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expect(page.locator('.stage-facts').getByText(/last run/)).toBeVisible();
    },
    areas: { sheet: 'app-digest-page app-sheet' },
  },
  {
    name: 'runs',
    looks: ['light', 'dark', 'phone'],
    host: 'app-runs-page',
    async open(page, request) {
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/collect/runs');
      await expect(page.locator('app-sheet [pane] h2')).toBeVisible();
    },
    areas: {
      list: 'app-runs-page app-run-list',
      pane: 'app-runs-page [pane]',
    },
  },
  {
    name: 'raw',
    looks: ['light', 'dark', 'phone'],
    host: 'app-raw-page',
    async open(page) {
      await page.goto('/collect/raw');
      await expect(page.locator('app-data-table tbody tr').first()).toBeVisible();
    },
    areas: { table: 'app-raw-page app-data-table' },
  },
  {
    name: 'vacancy',
    looks: ['light', 'dark', 'phone'],
    host: 'app-vacancy-page',
    async open(page, request) {
      const id = await idOf(request, '/api/vacancies?q=Settlement', LONG_ROLE);
      await page.goto(`/vacancy/${id}`);
      await expect(page.locator('app-vacancy-page h2')).toHaveText(LONG_ROLE);
      await expect(page.locator('app-company-card li').first()).toBeVisible();
    },
    areas: { main: 'app-vacancy-page [list]' },
  },
  {
    name: 'prepare',
    looks: ['light', 'dark', 'phone'],
    host: 'app-prepare-page',
    async open(page) {
      await page.goto('/prepare?list=apply');
      await page
        .locator('app-pick-list li', { hasText: 'Staff Software Engineer, Customer Data' })
        .locator('.pick')
        .click();
      await expect(page.locator('app-prepare-pane app-cv-fit h4').first()).toBeVisible();
      await expect(
        page.getByRole('tab', { name: 'CV & recommendations', selected: true }),
      ).toBeVisible();
    },
    areas: {
      list: 'app-prepare-page app-pick-list',
      pane: 'app-prepare-page app-prepare-pane',
    },
  },
  {
    name: 'companies',
    looks: ['light', 'dark', 'phone'],
    host: 'app-companies-page',
    async open(page, request) {
      const id = await idOf(request, '/api/companies', 'Helvetic Payments AG');
      await page.goto(`/companies?id=${id}`);
      await expect(page.locator('app-companies-page [pane] h3')).toHaveText('Helvetic Payments AG');
      await expect(page.locator('app-companies-page [pane] app-data-table tbody tr')).toHaveCount(
        2,
      );
    },
    areas: {
      list: 'app-companies-page [list] app-data-table',
      pane: 'app-companies-page [pane]',
    },
  },
  {
    name: 'companies-add-refused',
    looks: ['dark', 'phone'],
    host: 'app-companies-page',
    async open(page, request) {
      const id = await idOf(request, '/api/companies', 'Helvetic Payments AG');
      await page.goto(`/companies?id=${id}`);
      await expect(page.locator('app-companies-page [pane] h3')).toHaveText('Helvetic Payments AG');
      await page.locator('#new-company').fill('Helvetic Payments');
      await page.locator('form.add button[type=submit]').click();
      await expect(page.locator('form.add .notice-error')).toContainText('Helvetic Payments');
      await expect(page.locator('app-companies-page [pane] .notice-error')).toHaveCount(0);
      await page.locator('#new-company').scrollIntoViewIfNeeded();
    },
    areas: {},
  },
  {
    name: 'schedule',
    looks: ['light', 'dark', 'phone'],
    host: 'app-schedule-page',
    async open(page) {
      await page.goto('/settings/schedule');
      await expect(page.locator('.repeat .seg button').first()).toBeVisible();
    },
    areas: {},
  },
  {
    name: 'sources',
    host: 'app-sources-page',
    looks: ['phone'],
    async open(page) {
      await page.goto('/settings/sources');
      await expect(page.locator('section[aria-label="jobs.ch"]')).toBeVisible();
    },
    areas: {},
  },
];

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const screen of SCREENS) {
  for (const look of screen.looks) {
    test.describe(`${screen.name}, ${look}`, () => {
      test.use(LOOKS[look]);

      test('looks as agreed and passes the accessibility checks', async ({ page, request }) => {
        await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
        await screen.open(page, request);

        await expect(page).toHaveScreenshot(`${screen.name}-${look}.png`);
        await expectAccessible(page, screen.host);
      });
    });
  }

  if (Object.keys(screen.areas).length > 0) {
    test.describe(`${screen.name}, structure`, () => {
      test('keeps its parts', async ({ page, request }) => {
        await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
        await screen.open(page, request);

        for (const [area, selector] of Object.entries(screen.areas)) {
          await expectStructure(page.locator(selector), `${screen.name}-${area}.aria.yml`);
        }
      });
    });
  }
}
