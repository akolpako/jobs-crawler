import { type APIRequestContext, type Page } from '@playwright/test';
import { uploadElsewhere } from './cv-testing';
import { expect, expectAccessible, SERVER, test, withoutBubble } from './fixtures';

/** Google Gemini as the only provider, on that of the end-to-end server (`E2eModelClient`): nothing leaves the machine. */
const KEY = 'gemini-e2e-invented-000000-Kp3w';
/** A key the provider of the end-to-end server refuses a web search. */
const NO_SEARCH_KEY = 'gemini-e2e-invented-000000-nosearch';
const FREE_TIER = 'On the free tier Google uses what you send to improve its products.';
const NO_BRIEF =
  'No brief: the last built-in evaluation wrote none, because the key gives no web search.';

const TASKS = [
  'Card check',
  'Hard rules',
  'Rejection check',
  'Company briefs',
  'Rating',
  'Translation',
  'CV review',
  'CV for a vacancy',
];

const dialog = (page: Page) => page.getByRole('dialog');
const picker = (page: Page, task: string) =>
  page.getByRole('button', { name: new RegExp(`^${task}: `) });

const overflow = (page: Page) =>
  page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);

async function open(page: Page): Promise<void> {
  await page.goto('/settings/ai');
  await expect(picker(page, 'Rating')).toBeVisible();
}

async function setUp(page: Page, key: string): Promise<void> {
  await page.getByRole('button', { name: 'Set up: Google Gemini' }).click();
  await dialog(page).locator('input').fill(key);
  await page.getByRole('button', { name: 'Save key' }).click();
  await expect(page.getByText('Google Gemini: key accepted, 5 models.')).toBeVisible();
}

async function choose(page: Page, task: string, model: RegExp): Promise<void> {
  await picker(page, task).click();
  await page.getByRole('option', { name: model }).click();
}

async function chooseEveryTask(page: Page): Promise<void> {
  for (const task of TASKS) await choose(page, task, /4 Neon/i);
}

async function save(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Saved.', { exact: true })).toBeVisible();
}

async function evaluate(page: Page, request: APIRequestContext): Promise<void> {
  expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
  await page.goto('/digest');
  const tile = page.locator('app-digest-page li.stage[data-stage="evaluate"]');
  await tile.getByRole('button', { name: 'Start the built-in evaluation' }).click();
  const question = page.getByRole('alertdialog');
  await expect(question).toContainText('Google Gemini');
  await question.getByRole('button', { name: 'Evaluate' }).click();
  await expect(tile.locator('a.tile')).toHaveAttribute(
    'aria-description',
    /^Evaluate: built-in run done \d{2}:\d{2}: \d+ vacanc(y|ies) evaluated · \$\d+\.\d{2}/,
    { timeout: 20_000 },
  );
}

interface Company {
  id: string;
  shortBrief: { searchSuggestions: string[] } | null;
}

async function companies(request: APIRequestContext): Promise<Company[]> {
  return (await request.get(`${SERVER}/api/companies`)).json();
}

async function openPayments(page: Page, request: APIRequestContext): Promise<void> {
  const all: { id: string; name: string }[] = await (
    await request.get(`${SERVER}/api/companies`)
  ).json();
  const { id } = all.find((company) => company.name === 'Helvetic Payments AG')!;
  await page.goto(`/companies?id=${id}`);
}

test.describe('Google Gemini', () => {
  test('alone takes every task, evaluates with a cost and writes briefs with suggestions', async ({
    page,
    request,
  }) => {
    await uploadElsewhere(request);
    await open(page);
    await setUp(page, KEY);
    await picker(page, 'Rating').click();
    await expect(page.getByRole('option', { name: /3\.9 Flash/i })).toContainText('no price');
    await page.keyboard.press('Escape');

    await chooseEveryTask(page);
    await choose(page, 'Translation', /3\.9 Flash/i);
    await expect(page.locator('app-ai-page')).toContainText('without price: 1');
    await choose(page, 'Translation', /3\.8 Flash/i);
    await expect(page.locator('app-ai-page')).not.toContainText('without price');
    await page.getByLabel('Effort: Rating').selectOption('xhigh');
    await expect(page.locator('app-ai-page .total')).toContainText('$');
    await save(page);

    await page.getByRole('button', { name: 'Change: Google Gemini' }).click();
    await expect(dialog(page)).toContainText(FREE_TIER);
    await page.keyboard.press('Escape');

    await page.goto('/prepare?list=cv');
    await expect(page.locator('app-cv-panel')).toBeVisible();
    await expect(page.locator('app-cv-panel')).not.toContainText(/no model|API key|Anthropic/);

    await evaluate(page, request);
    await page.goto('/evaluate?view=runs');
    await expect(page.locator('app-run-list .runrow .sub').first()).toHaveText(
      /^\d+ evaluated · \$\d+\.\d{2}$/,
    );

    const written = (await companies(request)).find(
      (company) => company.shortBrief?.searchSuggestions.length,
    );
    expect(written, 'a brief with suggestions').toBeDefined();
    await page.goto(`/companies?id=${written!.id}`);
    await expect(
      page.frameLocator('iframe[title="Search suggestions"]').getByRole('link'),
    ).toHaveCount(3);
  });

  for (const [width, colorScheme] of [
    [1440, 'light'],
    [390, 'dark'],
  ] as const) {
    test(`warns about the free tier before a key is saved at ${width}px`, async ({ page }) => {
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      await open(page);

      await page.getByRole('button', { name: 'Set up: Google Gemini' }).click();

      await expect(dialog(page)).toContainText(FREE_TIER);
      expect(await overflow(page)).toBe(0);
      await expectAccessible(page, 'app-provider-dialog');
      await withoutBubble(page);
      await expect(dialog(page)).toHaveScreenshot(`gemini-key-${width}.png`);
    });

    test(`shows the search suggestions under a brief, isolated, at ${width}px`, async ({
      page,
      context,
      request,
    }) => {
      await context.route('https://example.com/**', (route) =>
        route.fulfill({ contentType: 'text/html', body: '<title>Search</title>' }),
      );
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      expect((await request.post(`${SERVER}/e2e/brief-suggestions`)).ok()).toBe(true);
      await openPayments(page, request);

      const frame = page.locator('app-search-suggestions iframe');
      await expect(frame).toHaveAttribute('sandbox', 'allow-popups allow-popups-to-escape-sandbox');
      const content = page.frameLocator('app-search-suggestions iframe');
      await expect(content.getByRole('link')).toHaveCount(3);
      expect(
        await content.locator('body').evaluate(() => document.documentElement.scrollHeight),
      ).toBeLessThanOrEqual(64);
      expect(await overflow(page)).toBe(0);
      await expectAccessible(page, 'app-companies-page');
      await frame.scrollIntoViewIfNeeded();
      await withoutBubble(page);
      await expect(page.locator('app-company-card').first()).toHaveScreenshot(
        `gemini-suggestions-${width}.png`,
      );

      const opened = context.waitForEvent('page');
      await content.getByRole('link', { name: 'company reviews' }).click();
      const tab = await opened;
      await expect(tab).toHaveURL('https://example.com/search?q=company');
      await expect(page).toHaveURL(/\/companies\?id=/);
    });
  }

  test('without Google Search writes no briefs, says why and does the other tasks', async ({
    page,
    request,
  }) => {
    await open(page);
    await setUp(page, NO_SEARCH_KEY);
    await chooseEveryTask(page);
    await save(page);

    await evaluate(page, request);

    await page.goto('/evaluate?view=runs');
    await page.getByRole('button', { name: /^Built-in/ }).click();
    await expect(page.locator('app-sheet [pane]')).toContainText(
      'Off for this run: the key gives no web search.',
    );
    await expect(page.locator('app-run-list .runrow .sub').first()).toContainText('evaluated');

    const without = (await companies(request)).find((company) => !company.shortBrief)!;
    await page.goto(`/companies?id=${without.id}`);
    await expect(page.locator('app-company-card').first()).toContainText(NO_BRIEF);
    await expectAccessible(page, 'app-companies-page');
  });
});
