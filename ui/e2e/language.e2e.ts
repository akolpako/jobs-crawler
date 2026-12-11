import AxeBuilder from '@axe-core/playwright';
import { type APIRequestContext, type Page } from '@playwright/test';
import {
  dayMasks,
  expect,
  expectRunsRead,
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
  await expect(page.locator('app-vacancy-page h1')).toHaveText(LONG_ROLE);
  await expect(page.locator('app-company-card li').first()).toBeVisible();
}

for (const language of ['ru', 'de'] as const) {
  test.describe(`screens, ${language}`, () => {
    test.use(LOOKS.light);

    test('Digest looks as agreed', async ({ page, request }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await speak(page, language);
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expectRunsRead(page, language);

      await expect(page).toHaveScreenshot(`digest-${language}-light.png`);
      await expectAccessible(page, 'app-digest-page');
    });

    test('Review with its pane looks as agreed', async ({ page }) => {
      await speak(page, language);
      const review = new ReviewScreen(page);
      await page.goto('/review?list=green');
      await expect(review.current).toBeVisible();
      await expect(review.pane).toContainText('Own the architecture of the settlement services');

      await expect(page).toHaveScreenshot(`review-${language}-light.png`);
      await expectAccessible(page, 'app-review-page');
    });

    test('Vacancy looks as agreed', async ({ page }) => {
      await speak(page, language);
      await openVacancy(page);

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

/** The axe violations of the whole page, each with its rule and elements. */
async function violations(page: Page): Promise<string[]> {
  const results = await new AxeBuilder({ page })
    .include('body')
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  return results.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target).join(' ')}`);
}

/** Opens `address` and waits for the heading of its page `host`. */
async function openScreen(page: Page, address: string, host: string): Promise<void> {
  await page.goto(address);
  await expect(page.locator(`${host} :is(h1, h2)`).first()).toBeVisible();
}

async function expectScreenAccessible(page: Page, address: string, language: string) {
  await expect.soft(page.locator('html'), `${address}: lang`).toHaveAttribute('lang', language);
  expect.soft(await violations(page), `${address}: axe`).toEqual([]);
}

for (const language of ['ru', 'de'] as const) {
  test.describe(`every screen, ${language}`, () => {
    test('every screen and Vacancy pass axe', async ({ page }) => {
      test.setTimeout(180_000);
      await speak(page, language);
      for (const [address, host] of ALL_SCREENS) {
        await openScreen(page, address, host);
        await expectScreenAccessible(page, address, language);
      }
      await openVacancy(page);
      await expectScreenAccessible(page, '/vacancy', language);
    });
  });
}

/** The placeholders of the inputs on the page that the input cuts: their text is wider than the room inside. */
function cutPlaceholders(page: Page): Promise<string[]> {
  return page.evaluate(() => {
    const context = document.createElement('canvas').getContext('2d');
    if (!context) return ['no canvas'];
    return [...document.querySelectorAll<HTMLInputElement>('input[placeholder]')]
      .filter((input) => input.offsetParent !== null)
      .filter((input) => {
        const style = getComputedStyle(input);
        context.font = style.font;
        const clearButton = input.type === 'search' ? parseFloat(style.fontSize) * 1.25 : 0;
        const room =
          input.clientWidth -
          parseFloat(style.paddingLeft) -
          parseFloat(style.paddingRight) -
          clearButton;
        return context.measureText(input.placeholder).width > room;
      })
      .map((input) => input.placeholder);
  });
}

/** Whether the text of the empty line of the Digest sources table sticks out of the visible part of its table. */
function emptyLineOverflow(page: Page): Promise<{ left: boolean; right: boolean }> {
  return page.locator('app-digest-page app-data-table').evaluate((table) => {
    const wrap = table.querySelector<HTMLElement>('.dt-wrap');
    const cell = table.querySelector<HTMLElement>('td.empty');
    if (!wrap || !cell) return { left: true, right: true };
    const range = document.createRange();
    range.selectNodeContents(cell);
    const text = range.getBoundingClientRect();
    const visible = wrap.getBoundingClientRect();
    return { left: text.left < visible.left, right: text.right > visible.right };
  });
}

/** Digest before any run: the empty line of the sources table stays inside the visible part of its table. */
async function digestEmptyLineWhole(page: Page): Promise<void> {
  await page.goto('/digest');
  await expect(page.locator('app-digest-page app-data-table td.empty')).toBeVisible();
  expect
    .soft(await emptyLineOverflow(page), '/digest: empty line of the sources')
    .toEqual({ left: false, right: false });
}

/** The labels of the funnel, a step's or a branch's, that run into another label or out of the chart. */
async function clashingFunnelLabels(page: Page): Promise<string[]> {
  return page.locator('app-funnel svg.chart').evaluate((chart) => {
    const frame = chart.getBoundingClientRect();
    const span = (boxes: DOMRect[]) => {
      const left = Math.min(...boxes.map((box) => box.left));
      const top = Math.min(...boxes.map((box) => box.top));
      const right = Math.max(...boxes.map((box) => box.right));
      const bottom = Math.max(...boxes.map((box) => box.bottom));
      return new DOMRect(left, top, right - left, bottom - top);
    };
    const labels = [...chart.querySelectorAll('g')]
      .map((group) => ({
        text: group.getAttribute('aria-label') ?? group.textContent?.trim() ?? '',
        boxes: [...group.querySelectorAll('text')].map((text) => text.getBoundingClientRect()),
      }))
      .filter(({ boxes }) => boxes.length > 0)
      .map(({ text, boxes }) => ({ text, box: span(boxes) }));
    const apart = (a: DOMRect, b: DOMRect) =>
      a.right <= b.left + 0.5 ||
      b.right <= a.left + 0.5 ||
      a.bottom <= b.top + 0.5 ||
      b.bottom <= a.top + 0.5;
    const outside = labels
      .filter(({ box }) => box.left < frame.left - 0.5 || box.right > frame.right + 0.5)
      .map(({ text }) => `${text} outside`);
    const clashes = labels.flatMap((a, i) =>
      labels
        .slice(i + 1)
        .filter((b) => !apart(a.box, b.box))
        .map((b) => `${a.text} / ${b.text}`),
    );
    return [...outside, ...clashes];
  });
}

/** Digest after the runs: every label of the funnel stands whole and apart. */
async function digestFunnelWhole(page: Page, request: APIRequestContext): Promise<void> {
  await request.post(`${SERVER}/e2e/runs`);
  await page.goto('/digest');
  await expect(page.locator('app-funnel text.name').first()).toBeVisible();
  expect.soft(await clashingFunnelLabels(page), '/digest: funnel labels').toEqual([]);
}

const NOTHING_TO_ADD = async () => {};

async function anApplication(request: APIRequestContext): Promise<void> {
  const response = await request.post(`${SERVER}/api/applications`, {
    data: { company: 'Example Systems AG', role: 'Java Engineer', appliedAt: '2026-11-02' },
  });
  expect(response.status()).toBe(201);
}

/** The screens with a search field, each with what it needs stored to show it. */
const SEARCH_SCREENS: readonly (readonly [
  string,
  string,
  (request: APIRequestContext) => Promise<void>,
])[] = [
  ['/collect/raw', 'app-raw-page', NOTHING_TO_ADD],
  ['/evaluate?view=rated&key=green', 'app-evaluate-page', NOTHING_TO_ADD],
  ['/companies', 'app-companies-page', NOTHING_TO_ADD],
  ['/applied', 'app-applied-page', anApplication],
  ['/settings/places', 'app-places-page', NOTHING_TO_ADD],
];

for (const language of ['ru', 'de'] as const) {
  for (const [look, options] of [
    ['wide', LOOKS.light],
    ['phone', LOOKS.phone],
  ] as const) {
    test.describe(`texts that fit, ${language}, ${look}`, () => {
      test.use(options);

      test('placeholders, funnel steps and the empty line of the sources show whole', async ({
        page,
        request,
      }) => {
        test.setTimeout(120_000);
        await speak(page, language);
        for (const [address, host, arrange] of SEARCH_SCREENS) {
          await arrange(request);
          await page.goto(address);
          await expect(page.locator(`${host} input[placeholder]:visible`).first()).toBeVisible();
          expect.soft(await cutPlaceholders(page), `${address}: cut placeholders`).toEqual([]);
        }
        await digestEmptyLineWhole(page);
        await digestFunnelWhole(page, request);
      });
    });
  }

  test.describe(`criteria, ${language}`, () => {
    test.use({ colorScheme: 'light', viewport: { width: 1440, height: 1900 } });

    test('looks as agreed', async ({ page }) => {
      await speak(page, language);
      await page.goto('/settings/criteria');
      await expect(page.locator('app-criteria-page h2')).toBeVisible();

      await expect(page).toHaveScreenshot(`criteria-${language}-light.png`, {
        mask: await dayMasks(page, { 'app-criteria-page .screen-head p': 600 }),
      });
    });
  });
}
