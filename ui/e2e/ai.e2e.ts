import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test, withoutBubble } from './fixtures';

/**
 * Settings → AI on the provider of the end-to-end server (`E2eModelClient`): the word a key ends with picks how the
 * provider answers its check, and nothing leaves the machine.
 */
const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
const REFUSED_KEY = 'sk-ant-e2e-invented-rejected';
const NO_MODEL_KEY = 'sk-ant-e2e-invented-nomodel';
const COST_LIMIT = 'Stop at … $ a run (empty: no limit)';
const ACCEPTED = 'Anthropic: key accepted, 4 models.';

interface Plan {
  evaluate: string;
  prepare: string;
  limits: { costUsd: number };
  tasks: { task: string; choice: string; tier: string | null; model: string | null }[];
}

async function open(page: Page): Promise<void> {
  await page.goto('/settings/ai');
  await expect(page.getByRole('button', { name: /^Rating: / })).toBeVisible();
}

async function storeKey(request: APIRequestContext, key = KEY): Promise<void> {
  const response = await request.put(`${SERVER}/api/model/providers/anthropic`, { data: { key } });
  expect(response.ok()).toBe(true);
}

async function storedPlan(request: APIRequestContext): Promise<Plan> {
  return (await request.get(`${SERVER}/api/model/plan`)).json();
}

async function storePlan(
  request: APIRequestContext,
  change: (stored: Plan) => object,
): Promise<void> {
  const stored = await storedPlan(request);
  const data = { ...stored, ...change(stored) };
  expect((await request.put(`${SERVER}/api/model/plan`, { data })).ok()).toBe(true);
}

/** The key is stored and every task follows Balanced. */
async function storeBalanced(request: APIRequestContext, key = KEY): Promise<void> {
  await storeKey(request, key);
  await storePlan(request, ({ tasks }) => ({
    tasks: tasks.map((task) => ({ ...task, choice: 'preset', tier: 'balanced' })),
  }));
}

function storeCostLimit(request: APIRequestContext, costUsd: number): Promise<void> {
  return storePlan(request, ({ limits }) => ({ limits: { ...limits, costUsd } }));
}

async function storedCostLimit(request: APIRequestContext): Promise<number> {
  return (await storedPlan(request)).limits.costUsd;
}

async function enterKey(page: Page, key: string): Promise<void> {
  await dialog(page).locator('input').fill(key);
  await page.getByRole('button', { name: 'Save key' }).click();
}

async function save(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Saved.', { exact: true })).toBeVisible();
}

/** Selects what the field holds, deletes it and saves. */
async function clearCostLimit(page: Page): Promise<void> {
  const field = page.getByLabel(COST_LIMIT);
  await field.selectText();
  await field.press('Delete');
  await expect(page.locator('#ai-cost-error')).toHaveCount(0);
  await save(page);
}

const dialog = (page: Page) => page.getByRole('dialog');
const keyResult = (page: Page) => page.locator('#provider-result');
const providers = (page: Page) => page.getByRole('list', { name: 'Providers' });
const picker = (page: Page, task: string) =>
  page.getByRole('button', { name: new RegExp(`^${task}: `) });
const preset = (page: Page, name: string) =>
  page.getByRole('group', { name: 'Fill all from a preset' }).getByRole('button', { name });
const worker = (page: Page, stage: string, name: string) =>
  page.getByRole('group', { name: `${stage} works with` }).getByRole('button', { name });

/**
 * Tabs from the focused control to the save bar and names each control on the way that was not wholly in the window
 * above the bar, with the names of all that had the focus.
 */
async function tabToSaveBar(page: Page): Promise<{ reached: string[]; hidden: string[] }> {
  const reached: string[] = [];
  const hidden: string[] = [];
  for (let steps = 0; steps < 60; steps++) {
    await page.keyboard.press('Tab');
    const focused = await page.evaluate(() => {
      const element = document.activeElement!;
      const bar = document.querySelector('app-ai-page .savebar .bar')!;
      const box = element.getBoundingClientRect();
      return {
        inBar: bar.contains(element),
        name: element.getAttribute('aria-label') ?? element.textContent!.trim(),
        clear: box.top >= 0 && box.bottom <= bar.getBoundingClientRect().top,
      };
    });
    if (focused.inBar) break;
    reached.push(focused.name);
    if (!focused.clear) hidden.push(focused.name);
  }
  return { reached, hidden };
}

/** One built-in run on the vacancies of `E2eFilterBatch`, waited for until it ends. */
async function evaluatedOnce(request: APIRequestContext): Promise<void> {
  await storeBalanced(request);
  expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
  expect((await request.post(`${SERVER}/api/evaluation/runs`)).status()).toBe(202);
  await expect
    .poll(
      async () => {
        const runs = await (await request.get(`${SERVER}/api/runs?stage=evaluate`)).json();
        return runs.items[0]?.status;
      },
      { timeout: 30_000 },
    )
    .toBe('ok');
}

test.describe('Settings, AI', () => {
  test('opens with nothing chosen and no key', async ({ page }) => {
    await open(page);

    await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Choose a model');
    await expect(picker(page, 'Translation')).toHaveAccessibleName('Translation: Off');
    await expect(page.getByRole('button', { name: 'Set up: Anthropic' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Set up: /jobs skill' })).toBeVisible();
    await expectAccessible(page, 'app-ai-page');
  });

  test('the first key proposes Balanced and only Save switches it on', async ({
    page,
    request,
  }) => {
    await open(page);
    await page.getByRole('button', { name: 'Set up: Anthropic' }).click();
    await expect(dialog(page).locator('input')).toBeFocused();
    await expectAccessible(page, 'app-ai-page');

    await enterKey(page, KEY);

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    await expect(providers(page)).toContainText('…Xq7d');
    await expect(preset(page, 'Balanced')).toHaveAttribute('aria-pressed', 'true');
    await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Sonnet 5.5, Anthropic');
    const before = (await storedPlan(request)).tasks.map((task) => task.choice);
    expect(new Set(before)).toEqual(new Set(['off', 'unset']));

    await save(page);

    const after = (await storedPlan(request)).tasks.map((task) => task.tier);
    expect(after).toEqual(Array(8).fill('balanced'));
    await page.reload();
    await expect(preset(page, 'Balanced')).toHaveAttribute('aria-pressed', 'true');
  });

  test('keeps the stored key when its replacement is refused', async ({ page, request }) => {
    await storeKey(request);
    await open(page);

    await page.getByRole('button', { name: 'Change: Anthropic' }).click();
    await enterKey(page, REFUSED_KEY);

    await expect(keyResult(page)).toContainText('Nothing is saved.');
    await expect(dialog(page).locator('input')).toBeFocused();
    await expectAccessible(page, 'app-ai-page');
    await page.keyboard.press('Escape');
    await expect(dialog(page)).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Change: Anthropic' })).toBeFocused();
    await page.reload();
    await expect(providers(page)).toContainText('…Xq7d');
  });

  test('stores a key it cannot ask the provider about and says so', async ({ page }) => {
    await open(page);

    await page.getByRole('button', { name: 'Set up: Anthropic' }).click();
    await enterKey(page, 'sk-ant-e2e-invented-offline');

    await expect(
      page.getByText('Anthropic: key saved but not checked, there was no answer.'),
    ).toBeVisible();
    await expect(providers(page)).toContainText('not checked yet');
    await page.getByRole('button', { name: 'Change: Anthropic' }).click();
    await page.getByRole('button', { name: 'Check key' }).click();
    await expect(keyResult(page)).toHaveText('Anthropic did not answer.');
  });

  test('names the tasks before it deletes the key they use', async ({ page, request }) => {
    await storeBalanced(request);
    await open(page);

    await page.getByRole('button', { name: 'Change: Anthropic' }).click();
    await page.getByRole('button', { name: 'Delete key' }).click();
    await expect(keyResult(page)).toContainText('Will have no model: Card check, Hard rules');
    await expectAccessible(page, 'app-ai-page');
    await page.getByRole('button', { name: 'Delete anyway' }).click();

    await expect(page.getByText('Anthropic: key deleted.')).toBeVisible();
    await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Choose a model');
    await expect(picker(page, 'Translation')).toHaveAccessibleName('Translation: Off');
    await expect(page.getByRole('button', { name: 'Set up: Anthropic' })).toBeVisible();
  });

  test('takes a model and an effort for one task with the keyboard', async ({ page, request }) => {
    await storeBalanced(request);
    await open(page);

    await picker(page, 'Rating').press('Enter');
    await expect(page.getByRole('listbox')).toBeVisible();
    await expectAccessible(page, 'app-ai-page');
    await page.keyboard.press('End');
    await page.keyboard.press('Enter');
    await expect(picker(page, 'Rating')).toBeFocused();
    await expect(picker(page, 'Rating')).not.toHaveAccessibleName('Rating: Sonnet 5.5, Anthropic');
    await page.getByLabel('Effort: Rating').selectOption('low');
    await save(page);

    const { tasks } = await storedPlan(request);
    expect(tasks.find((it) => it.task === 'rating')).toMatchObject({
      choice: 'fixed',
      effort: 'low',
    });
    expect(tasks.filter((it) => it.choice === 'preset')).toHaveLength(7);
    await expect(preset(page, 'Balanced')).toHaveAttribute('aria-pressed', 'false');
  });

  test('keeps the open list at its button while the page scrolls', async ({ page, request }) => {
    await storeBalanced(request);
    await open(page);
    const button = picker(page, 'Rating');
    await button.click();
    const list = page.getByRole('listbox');
    await expect(list).toBeVisible();
    const before = (await button.boundingBox())!;

    await page.mouse.move(before.x - 20, before.y);
    await page.mouse.wheel(0, 120);

    await expect.poll(async () => (await button.boundingBox())!.y).toBeLessThan(before.y - 60);
    await expect
      .poll(async () => {
        const at = (await button.boundingBox())!;
        const box = (await list.boundingBox())!;
        const gap = box.y > at.y ? box.y - at.y - at.height : at.y - box.y - box.height;
        return Math.abs(gap);
      })
      .toBeLessThan(20);
  });

  test('says which model a preset stands in for', async ({ page, request }) => {
    await storeBalanced(request, 'sk-ant-e2e-invented-fallback');
    await open(page);

    await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Sonnet 5, Anthropic');
    await page.getByRole('list', { name: 'Evaluate' }).getByText('Rating', { exact: true }).hover();

    await expect(page.locator('.tip-bubble')).toContainText(
      'Stands in for claude-sonnet-5-5, which this key does not offer.',
    );
  });

  test('counts a model without a price apart from the total', async ({ page, request }) => {
    await storeBalanced(request, 'sk-ant-e2e-invented-newmodel');
    await open(page);

    await picker(page, 'Rating').click();
    await page.getByRole('option', { name: /Sonnet 5\.7/ }).click();

    await expect(page.locator('app-ai-page .total')).toContainText('without price: 1');
  });

  test('leaves a stage to /jobs and brings its models back', async ({ page, request }) => {
    await storeBalanced(request);
    await open(page);

    await worker(page, 'Evaluate', '/jobs skill').click();
    await expect(page.getByRole('heading', { name: 'Set up the /jobs skill' })).toBeVisible();
    await expect(dialog(page)).toContainText(new URL(page.url()).origin);
    await expectAccessible(page, 'app-ai-page');
    await dialog(page).getByRole('button', { name: 'Close' }).click();
    await expect(picker(page, 'Rating')).toHaveCount(0);
    await expect(picker(page, 'CV review')).toBeVisible();
    await save(page);

    const plan = await storedPlan(request);
    expect(plan).toMatchObject({ evaluate: 'agent', prepare: 'api' });
    expect(plan.tasks.find((it) => it.task === 'rating')?.tier).toBe('balanced');
    await worker(page, 'Evaluate', 'API models').click();
    await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Sonnet 5.5, Anthropic');
  });

  test('refuses a pasted text that is no amount and keeps the stored limit', async ({
    page,
    context,
    request,
  }) => {
    await storeCostLimit(request, 5);
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await open(page);
    await page.evaluate(() => navigator.clipboard.writeText('abc'));

    await page.getByLabel(COST_LIMIT).selectText();
    await page.getByLabel(COST_LIMIT).press('ControlOrMeta+v');

    await expect(page.locator('#ai-cost-error')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Save', exact: true })).toBeDisabled();
    expect(await storedCostLimit(request)).toBe(5);
    await clearCostLimit(page);
    expect(await storedCostLimit(request)).toBe(0);
  });

  for (const typed of ['-', 'e', '1e', 'abc']) {
    test(`refuses "${typed}" typed as the money limit`, async ({ page, request }) => {
      await storeCostLimit(request, 5);
      await open(page);
      await expect(page.getByLabel(COST_LIMIT)).toHaveValue('5');

      await page.getByLabel(COST_LIMIT).selectText();
      await page.getByLabel(COST_LIMIT).pressSequentially(typed);
      await page.getByLabel(COST_LIMIT).press('Enter');

      await expect(page.locator('#ai-cost-error')).toBeVisible();
      expect(await storedCostLimit(request)).toBe(5);
      await clearCostLimit(page);
      expect(await storedCostLimit(request)).toBe(0);
    });
  }

  for (const [width, height] of [
    [1440, 900],
    [390, 844],
  ]) {
    test(`keeps the focused control above the save bar at ${width}px`, async ({
      page,
      request,
    }) => {
      await page.setViewportSize({ width, height });
      await storeBalanced(request);
      await open(page);
      await preset(page, 'Economy').focus();
      await page.keyboard.press('Enter');

      const { reached, hidden } = await tabToSaveBar(page);

      expect(reached).toContain('API models');
      expect(reached.length).toBeGreaterThan(20);
      expect(hidden).toEqual([]);
    });
  }

  for (const [width, colorScheme] of [
    [1440, 'light'],
    [390, 'dark'],
  ] as const) {
    test(`says why no model can be chosen at ${width}px`, async ({ page, request }) => {
      await page.emulateMedia({ colorScheme });
      await page.setViewportSize({ width, height: 900 });
      await storeKey(request, NO_MODEL_KEY);
      await open(page);

      await preset(page, 'Balanced').click();

      await expect(picker(page, 'Rating')).toHaveAccessibleName('Rating: Choose a model');
      await expect(
        page.getByText('This Anthropic key opens none of the models the presets use.'),
      ).toBeVisible();
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-ai-page');
      await withoutBubble(page);
      await expect(page).toHaveScreenshot(`ai-no-models-${width}.png`);

      const fix = page.getByRole('button', { name: 'Change', exact: true });
      expect((await fix.boundingBox())!.height).toBeGreaterThanOrEqual(width < 900 ? 40 : 1);
      await fix.click();
      await expect(dialog(page)).toHaveAccessibleName('Anthropic');

      await dialog(page).locator('input').fill(KEY);
      await page.getByRole('button', { name: 'Save key' }).click();
      await expect(fix).toBeHidden();
      await expect(page.getByRole('heading', { name: 'AI', exact: true })).toBeFocused();
    });
  }

  test('says the spend of the last 30 days', async ({ page, request }) => {
    const usage = page.locator('app-ai-page .usage');
    await open(page);
    await expect(usage).toContainText('Last 30 days: no runs.');

    await evaluatedOnce(request);
    await open(page);

    await expect(usage).toContainText(/Last 30 days: \$\d+\.\d\d, 1 run/);
  });

  test('says the settings could not be read and offers Retry', async ({ page }) => {
    await page.route('**/api/model/options', (route) => route.abort());
    await page.goto('/settings/ai');

    await expect(page.getByRole('alert')).toContainText('Could not read the settings of AI');
    await expectAccessible(page, 'app-ai-page');
    await page.unroute('**/api/model/options');
    await page.getByRole('button', { name: 'Retry' }).click();

    await expect(picker(page, 'Rating')).toBeVisible();
  });

  test.describe('on a phone', () => {
    test.use({ viewport: { width: 390, height: 1900 } });

    test('does not scroll sideways', async ({ page, request }) => {
      await storeBalanced(request);
      await storePlan(request, () => ({ prepare: 'agent' }));
      await open(page);
      await withoutBubble(page);

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-ai-page');
      await expect(page).toHaveScreenshot('ai-phone.png');
    });
  });

  for (const theme of ['light', 'dark'] as const) {
    test.describe(`${theme} theme`, () => {
      test.use({ colorScheme: theme, viewport: { width: 1440, height: 1200 } });

      test('looks as agreed without a key', async ({ page }) => {
        await open(page);
        await withoutBubble(page);

        await expect(page).toHaveScreenshot(`ai-empty-${theme}.png`);
      });

      test('looks as agreed', async ({ page, request }) => {
        await storeBalanced(request);
        await open(page);
        await preset(page, 'Better').click();
        await withoutBubble(page);

        await expect(page).toHaveScreenshot(`ai-${theme}.png`);
        await expectAccessible(page, 'app-ai-page');
      });

      test('the list of models looks as agreed', async ({ page, request }) => {
        await storeBalanced(request);
        await open(page);
        await picker(page, 'Company briefs').click();

        await expect(page.getByRole('listbox')).toHaveScreenshot(`ai-models-${theme}.png`);
      });

      test('limit errors keep the fields on one line', async ({ page }) => {
        await open(page);

        await page.getByLabel('Up to … vacancies a step').fill('1.5');
        await page.getByLabel(COST_LIMIT).fill('-1');

        await expect(page.locator('#ai-cost-error')).toBeVisible();
        await page.locator('app-ai-page app-save-bar').hover();
        await page.mouse.wheel(0, 5000);
        await expect(page.locator('#ai-cost-error')).toBeInViewport({ ratio: 1 });
        await expect(page.locator('app-ai-page .limits')).toHaveScreenshot(
          `ai-limits-errors-${theme}.png`,
        );
        await expectAccessible(page, 'app-ai-page');
      });
    });
  }
});
