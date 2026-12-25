import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/**
 * The built-in evaluation end to end on the provider of the end-to-end server (`E2eModelClient`): the word a key ends
 * with picks how the provider answers, and nothing leaves the machine.
 */
const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
const ON_SKILL = 'Run /jobs evaluate in Claude Code';
const NO_MODEL_KEY = 'sk-ant-e2e-invented-nomodel';

interface Plan {
  tasks: { task: string }[];
}

async function saveKey(request: APIRequestContext, key: string): Promise<void> {
  const response = await request.put(`${SERVER}/api/model/key`, { data: { key } });
  expect(response.ok()).toBe(true);
}

/** The key that takes every model and the vacancies of `E2eFilterBatch` waiting for the filter. */
async function readyToEvaluate(request: APIRequestContext): Promise<void> {
  await saveKey(request, KEY);
  expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
}

function tile(page: Page) {
  return page.locator('app-digest-page li.stage[data-stage="evaluate"]');
}

function stripButton(page: Page) {
  return page.locator('header li.stage[data-stage="evaluate"] .run');
}

/**
 * Presses play on the Evaluate tile of Digest, agrees and waits until the run has ended: play comes back, or turns
 * grey when the run left nothing in the queues.
 */
async function evaluateFromDigest(page: Page): Promise<void> {
  await page.goto('/digest');
  await tile(page).getByRole('button', { name: 'Start the built-in evaluation' }).click();
  const question = page.getByRole('alertdialog');
  await expect(question).toContainText('vacancies a step: up to 100');
  await question.getByRole('button', { name: 'Evaluate' }).click();
  await expect(
    tile(page).getByRole('button', {
      name: /^(Start the built-in evaluation|Nothing to evaluate: the queues are empty)$/,
    }),
  ).toBeVisible({ timeout: 20_000 });
}

/** Changes the stored plan of the AI tasks. */
async function storePlan(
  request: APIRequestContext,
  change: (stored: Plan) => object,
): Promise<void> {
  const stored: Plan = await (await request.get(`${SERVER}/api/model/plan`)).json();
  const data = { ...stored, ...change(stored) };
  expect((await request.put(`${SERVER}/api/model/plan`, { data })).ok()).toBe(true);
}

/** The model of each task in the pane of the selected run. */
function modelOf(page: Page, task: string) {
  return page.locator(`app-sheet [pane] .models dt:text-is("${task}") + dd`);
}

/** Opens the table of tokens and cost under More in the pane of the selected run. */
async function openUsage(page: Page): Promise<void> {
  await page.locator('app-sheet [pane] app-more summary').click();
}

/** The table of tokens and cost is no wider than its pane, and the cost of every model is in view. */
async function expectWholeTable(page: Page): Promise<void> {
  await openUsage(page);
  const wrap = page.locator('app-sheet [pane] .usage-wrap');
  await expect(wrap).toBeVisible();
  const outside = await wrap.evaluate((element) => {
    const box = element.getBoundingClientRect();
    return [...element.querySelectorAll('th, td')]
      .map((cell) => cell.getBoundingClientRect())
      .filter((cell) => cell.left < box.left - 0.5 || cell.right > box.right + 0.5).length;
  });
  expect(outside).toBe(0);
  expect(await wrap.evaluate((element) => element.scrollWidth - element.clientWidth)).toBe(0);
}

const NO_KEY = 'Set an API key in Settings → AI, or run /jobs evaluate in Claude Code';

test.describe('Built-in evaluation', () => {
  test('without a key play is a grey link to Settings → AI', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
    await page.goto('/evaluate');

    const play = stripButton(page);
    await expect(play).toHaveAccessibleName(NO_KEY);
    await expect(page.locator('app-waiting-view .next-step')).toHaveText(
      'Run /jobs evaluate in Claude Code to evaluate them.',
    );
    await play.click();

    await expect(page).toHaveURL(/\/settings\/ai$/);
  });

  test('evaluates the queues from Digest and lists the run in Evaluate → Runs', async ({
    page,
    request,
  }) => {
    await readyToEvaluate(request);

    await evaluateFromDigest(page);

    await expect(tile(page).locator('.bdg.warn')).toHaveCount(0);
    await expect(tile(page).locator('a.tile')).toHaveAttribute(
      'aria-description',
      /^Evaluate: built-in run done \d{2}:\d{2}: \d+ vacanc(y|ies) evaluated · \$\d+\.\d{2}/,
      { timeout: 20_000 },
    );
    await expectAccessible(page, 'app-digest-page');
    await page.goto('/evaluate?view=runs');
    await page.getByRole('button', { name: /^Built-in/ }).click();
    const row = page.locator('app-run-list .runrow').first();
    await expect(row).toContainText('Built-in');
    await expect(row.locator('.sub')).toHaveText(/^\d+ evaluated · \$\d+\.\d{2}$/);
    const pane = page.locator('app-sheet [pane]');
    await expect(modelOf(page, 'Hard rules')).toContainText('Haiku 5.5');
    await expect(modelOf(page, 'Rating')).toContainText('Sonnet 5.5');
    await expect(pane.locator('h4 small.dotted')).toHaveAttribute(
      'aria-description',
      /At the prices of/,
    );
    await openUsage(page);
    await expect(pane.locator('.usage tbody tr').first()).toContainText('claude-haiku-5-5');
    await expect(pane).not.toContainText('0 taken: 0 passed');
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('shows the model and the effort of each task of a run', async ({ page, request }) => {
    await readyToEvaluate(request);
    await storePlan(request, ({ tasks }) => ({
      tasks: tasks.map((task) =>
        task.task === 'rating'
          ? {
              task: task.task,
              choice: 'fixed',
              tier: null,
              provider: 'anthropic',
              model: 'claude-opus-5-5',
              effort: 'low',
            }
          : task,
      ),
    }));
    await evaluateFromDigest(page);
    await page.goto('/evaluate?view=runs');
    await page.getByRole('button', { name: /^Built-in/ }).click();

    await expect(modelOf(page, 'Rating')).toHaveText('Opus 5.5, effort low');
    await expect(modelOf(page, 'Hard rules')).toContainText('Haiku 5.5');
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('with Evaluate on /jobs play is grey and says where the evaluation runs', async ({
    page,
    request,
  }) => {
    await readyToEvaluate(request);
    await storePlan(request, () => ({ evaluate: 'agent' }));
    await page.goto('/evaluate');

    const play = stripButton(page);
    await expect(play).toHaveAccessibleName(ON_SKILL);
    await expect(play).toHaveAttribute('aria-disabled', 'true');
    await play.focus();
    await expect(page.getByRole('tooltip', { includeHidden: true })).toHaveText(ON_SKILL);
    await play.press('Enter');

    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(page).toHaveURL(/\/evaluate$/);
    await expect(page.locator('app-waiting-view .next-step')).toHaveText(
      'Run /jobs evaluate in Claude Code to evaluate them.',
    );
    await expect(page.locator('app-stage-hint')).not.toContainText('API key');
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('the table of tokens and cost shows every column without scrolling at 1360px', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({ width: 1360, height: 900 });
    await readyToEvaluate(request);
    await evaluateFromDigest(page);
    await page.goto('/evaluate?view=runs');
    await page.getByRole('button', { name: /^Built-in/ }).click();

    await expectWholeTable(page);
  });

  test('the question before a run names who gets what and links to Settings → AI', async ({
    page,
    request,
  }) => {
    await readyToEvaluate(request);
    await page.goto('/digest');
    await tile(page).getByRole('button', { name: 'Start the built-in evaluation' }).click();

    const question = page.getByRole('alertdialog');
    await expect(question).toContainText('Evaluate with Anthropic, vacancies a step: up to 100');
    await expect(question).toContainText('Anthropic gets ');

    await question.getByRole('link', { name: 'Settings → AI' }).click();

    await expect(page).toHaveURL(/\/settings\/ai$/);
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
  });

  test('play follows a key saved in Settings → AI at once', async ({ page }) => {
    await page.goto('/settings/ai');
    await page.getByRole('button', { name: 'Set up: Anthropic' }).click();
    await page.getByRole('textbox', { name: 'API key', exact: true }).fill(KEY);
    await page.getByRole('button', { name: 'Save key' }).click();
    await page.getByRole('button', { name: 'Save', exact: true }).click();

    await expect(stripButton(page)).not.toHaveAccessibleName(NO_KEY, { timeout: 5_000 });
  });

  test('says on Digest when no model is available to the key', async ({ page, request }) => {
    await saveKey(request, NO_MODEL_KEY);

    await evaluateFromDigest(page);

    await expect(tile(page).locator('.bdg.warn')).toBeVisible();
    const line = page.locator('app-attention li').filter({ hasText: 'Evaluation stopped' });
    await expect(line).toContainText(
      'Evaluation stopped: there was no model for the task “Hard rules” (Anthropic).',
    );
    await page.goto('/evaluate');
    const problem = page.locator('app-stage-problems');
    await expect(problem).toContainText(
      'Evaluation stopped: there was no model for the task “Hard rules” (Anthropic).',
    );
    await expectAccessible(page, 'app-evaluate-page');
    await problem.getByRole('link', { name: 'Choose model' }).click();
    await expect(page).toHaveURL(/\/settings\/ai$/);
  });
});

test.describe('Built-in evaluation by touch', () => {
  test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

  test('a tap on the grey play says why', async ({ page, request }) => {
    await readyToEvaluate(request);
    await storePlan(request, () => ({ evaluate: 'agent' }));
    await page.goto('/digest');

    // Playwright waits for an `aria-disabled` button to be enabled; a finger does not.
    await tile(page).locator('button.run').tap({ force: true });

    await expect(page.locator('.tip-bubble')).toBeVisible();
    await expect(page.locator('.tip-bubble')).toHaveText(ON_SKILL);
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
  });
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, use] of Object.entries(LOOKS)) {
  test.describe(`Built-in evaluation, ${look}`, () => {
    test.use(use);

    test('the failed run looks as agreed on Digest and passes the accessibility checks', async ({
      page,
      request,
    }) => {
      await saveKey(request, NO_MODEL_KEY);
      await evaluateFromDigest(page);
      await expect(tile(page).locator('.bdg.warn')).toBeVisible();
      // The focus may be on play, back from the question, with its bubble: not part of this picture.
      await tile(page).locator('button.run').blur();

      await expect(page.locator('app-digest-page .box.flow')).toHaveScreenshot(
        `built-in-failed-flow-${look}.png`,
      );
      await expectAccessible(page, 'app-digest-page');
    });

    test('the pane of a built-in run looks as agreed and passes the accessibility checks', async ({
      page,
      request,
    }) => {
      await readyToEvaluate(request);
      await evaluateFromDigest(page);
      await page.goto('/evaluate?view=runs');
      await page.getByRole('button', { name: /^Built-in/ }).click();
      const pane = page.locator('app-sheet [pane]');
      await expect(modelOf(page, 'Rating')).toContainText('Sonnet 5.5');
      await expect(page.locator('app-toolbar button').filter({ hasText: /^\s*Agent/ })).toHaveText(
        /^\s*Agent\s*$/,
      );
      await expectWholeTable(page);

      await expect(pane).toHaveScreenshot(`built-in-pane-${look}.png`, {
        mask: [
          pane.locator('.screen-head h2'),
          pane.locator('app-kv').first().locator('dd').nth(2),
        ],
      });
      await expectAccessible(page, 'app-evaluate-page');
    });
  });
}
