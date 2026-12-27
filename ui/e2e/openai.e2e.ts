import { type Page } from '@playwright/test';
import { balanced, changePlan, storedPlan, storeKey, uploadElsewhere } from './cv-testing';
import { expect, expectAccessible, SERVER, test, withoutBubble } from './fixtures';

/** OpenAI beside Anthropic on the provider of the end-to-end server (`E2eModelClient`): nothing leaves the machine. */
const ANTHROPIC_KEY = 'sk-ant-e2e-invented-0000-Xq7d';
const OPENAI_KEY = 'sk-proj-e2e-invented-000000-Mw4p';
const ONLY_ANTHROPIC = 'Presets are for Anthropic only: choose a model for each task below.';

const dialog = (page: Page) => page.getByRole('dialog');
const picker = (page: Page, task: string) =>
  page.getByRole('button', { name: new RegExp(`^${task}: `) });
const presets = (page: Page) => page.getByRole('group', { name: 'Fill all from a preset' });

async function open(page: Page): Promise<void> {
  await page.goto('/settings/ai');
  await expect(picker(page, 'Rating')).toBeVisible();
}

async function enterKey(page: Page, key: string): Promise<void> {
  await dialog(page).locator('input').fill(key);
  await page.getByRole('button', { name: 'Save key' }).click();
}

async function setUpOpenAi(page: Page, key = OPENAI_KEY): Promise<void> {
  await page.getByRole('button', { name: 'Set up: OpenAI' }).click();
  await enterKey(page, key);
}

async function choose(page: Page, task: string, model: RegExp): Promise<void> {
  await picker(page, task).click();
  await page.getByRole('option', { name: model }).click();
}

async function save(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Saved.', { exact: true })).toBeVisible();
}

const overflow = (page: Page) =>
  page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);

test.describe('OpenAI', () => {
  test('takes some tasks beside Anthropic and shows its models and cost of a run', async ({
    page,
    request,
  }) => {
    await storeKey(request, ANTHROPIC_KEY);
    await changePlan(request, balanced);
    expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
    await open(page);

    await setUpOpenAi(page);
    await expect(page.getByText('OpenAI: key accepted, 4 models.')).toBeVisible();
    await choose(page, 'Hard rules', /6 Luna/i);
    await choose(page, 'Rating', /6\.2 Sol/i);
    await page.getByLabel('Effort: Rating').selectOption('low');
    await expect(page.locator('app-ai-page .total')).toContainText('$');
    await expect(presets(page)).toBeVisible();
    await expectAccessible(page, 'app-ai-page');
    await save(page);
    const { tasks } = await storedPlan(request);
    expect(tasks.find((it) => it.task === 'rating')).toMatchObject({
      provider: 'openai',
      model: 'gpt-6.2-sol',
    });

    await page.goto('/digest');
    const tile = page.locator('app-digest-page li.stage[data-stage="evaluate"]');
    await tile.getByRole('button', { name: 'Start the built-in evaluation' }).click();
    const question = page.getByRole('alertdialog');
    await expect(question).toContainText('OpenAI');
    await question.getByRole('button', { name: 'Evaluate' }).click();
    await expect(tile.locator('a.tile')).toHaveAttribute(
      'aria-description',
      /^Evaluate: built-in run done \d{2}:\d{2}: \d+ vacanc(y|ies) evaluated · \$\d+\.\d{2}/,
      { timeout: 20_000 },
    );

    await page.goto('/evaluate?view=runs');
    await page.getByRole('button', { name: /^Built-in/ }).click();
    const pane = page.locator('app-sheet [pane]');
    await expect(pane.locator('.models dt:text-is("Rating") + dd')).toContainText(/6\.2 Sol/i);
    await expect(page.locator('app-run-list .runrow .sub').first()).toHaveText(
      /^\d+ evaluated · \$\d+\.\d{2}$/,
    );
    await pane.locator('app-more summary').click();
    await expect(pane.locator('.usage')).toContainText('gpt-6.2-sol');
    await expect(pane.locator('.usage')).toContainText('claude-');
  });

  for (const [width, colorScheme] of [
    [1440, 'light'],
    [390, 'dark'],
  ] as const) {
    test(`alone asks for a model for each task at ${width}px`, async ({ page }) => {
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      await open(page);

      await setUpOpenAi(page);

      await expect(page.getByText(ONLY_ANTHROPIC)).toBeVisible();
      await expect(presets(page)).toHaveCount(0);
      await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Choose a model');
      expect(await overflow(page)).toBe(0);
      await expectAccessible(page, 'app-ai-page');
      await withoutBubble(page);
      await expect(page).toHaveScreenshot(`openai-only-${width}.png`);

      await choose(page, 'Rating', /6\.2 Sol/i);
      await expect(page.locator('app-ai-page .total')).toContainText('$');
    });

    test(`lists its models beside Anthropic's at ${width}px`, async ({ page, request }) => {
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      await storeKey(request, ANTHROPIC_KEY);
      await changePlan(request, balanced);
      await open(page);
      await setUpOpenAi(page);

      await picker(page, 'Rating').click();
      const list = page.getByRole('listbox');
      await list.getByRole('option', { name: /6\.3 Astra/i }).scrollIntoViewIfNeeded();
      await withoutBubble(page);

      await expect(list).toHaveScreenshot(`openai-models-${width}.png`);
      expect(await overflow(page)).toBe(0);
    });
  }

  test('alone with nothing saved makes the other screens ask for a model', async ({
    page,
    request,
  }) => {
    expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
    await uploadElsewhere(request);
    await open(page);
    await setUpOpenAi(page);
    await expect(page.getByText(ONLY_ANTHROPIC)).toBeVisible();

    await page.goto('/evaluate');
    await expect(page.locator('header li.stage[data-stage="evaluate"] .run')).toHaveAccessibleName(
      'Choose a model for the task “Hard rules” in Settings → AI, or run /jobs evaluate in Claude Code',
    );
    await page.goto('/prepare?list=cv');
    const panel = page.locator('app-cv-panel');
    await expect(panel).toContainText('has no model it can use: choose one in Settings → AI.');
    await expect(panel).not.toContainText(/API key|Anthropic/);
  });

  test('says that a key is refused, keeps an unchecked one and names what a delete leaves', async ({
    page,
  }) => {
    await open(page);

    await setUpOpenAi(page, 'sk-proj-e2e-invented-rejected');
    await expect(page.locator('#provider-result')).toContainText('OpenAI');
    await expect(page.locator('#provider-result')).toContainText('Nothing is saved.');
    await enterKey(page, 'sk-proj-e2e-invented-offline');
    await expect(
      page.getByText('OpenAI: key saved but not checked, there was no answer.'),
    ).toBeVisible();

    await page.getByRole('button', { name: 'Change: OpenAI' }).click();
    await enterKey(page, OPENAI_KEY);
    await expect(page.getByText('OpenAI: key accepted, 4 models.')).toBeVisible();
    await choose(page, 'Rating', /6\.2 Sol/i);
    await save(page);

    await page.getByRole('button', { name: 'Change: OpenAI' }).click();
    await page.getByRole('button', { name: 'Delete key' }).click();
    await expect(page.locator('#provider-result')).toContainText('Will have no model: Rating');
    await page.getByRole('button', { name: 'Delete anyway' }).click();
    await expect(page.getByText('OpenAI: key deleted.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Set up: OpenAI' })).toBeVisible();
  });
});
