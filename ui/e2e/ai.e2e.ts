import { type APIRequestContext, type Page } from '@playwright/test';
import { dayMasks, expect, expectAccessible, SERVER, test, withoutBubble } from './fixtures';

/**
 * Settings → AI on the provider of the end-to-end server (`E2eModelClient`): the word a key ends with picks how the
 * provider answers its check, and nothing leaves the machine.
 */
const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
const REFUSED_KEY = 'sk-ant-e2e-invented-rejected';
const REFUSAL = 'Anthropic did not accept the key: check it or create a new one';
const COST_LIMIT = 'Stop at … $ a run (empty: no limit)';

async function open(page: Page): Promise<void> {
  await page.goto('/settings/ai');
  await expect(page.getByRole('radio', { name: /^Balanced/ })).toBeVisible();
}

async function saveKey(page: Page, key: string): Promise<void> {
  await page.getByRole('textbox', { name: 'API key', exact: true }).fill(key);
  await page.getByRole('button', { name: 'Save key' }).click();
}

async function storeCostLimit(request: APIRequestContext, costUsd: number): Promise<void> {
  const settings = await (await request.get(`${SERVER}/api/model/settings`)).json();
  const data = { ...settings, limits: { ...settings.limits, costUsd } };
  expect((await request.put(`${SERVER}/api/model/settings`, { data })).ok()).toBe(true);
}

async function storedCostLimit(request: APIRequestContext): Promise<number> {
  return (await (await request.get(`${SERVER}/api/model/settings`)).json()).limits.costUsd;
}

/** Selects what the field holds, deletes it and saves. */
async function clearCostLimit(page: Page): Promise<void> {
  const field = page.getByLabel(COST_LIMIT);
  await field.selectText();
  await field.press('Delete');
  await expect(page.locator('#ai-cost-error')).toHaveCount(0);
  await page.getByRole('button', { name: 'Save', exact: true }).click();
  await expect(page.getByText('Saved.', { exact: true })).toBeVisible();
}

function tier(page: Page, name: RegExp) {
  return page.locator('label.tier').filter({ has: page.getByRole('radio', { name }) });
}

function result(page: Page) {
  return page.locator('app-ai-key-card .result');
}

function keyError(page: Page) {
  return page.locator('#ai-key-error');
}

function foot(page: Page) {
  return page.locator('app-ai-page .foot');
}

/** One built-in run on the vacancies of `E2eFilterBatch`, waited for until it ends. */
async function evaluatedOnce(request: APIRequestContext): Promise<void> {
  expect((await request.put(`${SERVER}/api/model/key`, { data: { key: KEY } })).ok()).toBe(true);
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
  test('without a key the tiers show the expected models and can be saved', async ({ page }) => {
    await open(page);

    await expect(
      page.getByText('Expected models: the server picks them once a key is saved.'),
    ).toBeVisible();
    await expect(tier(page, /^Balanced/).locator('.mods')).toHaveText('Haiku 5.5 · Sonnet 5.5');
    await expect(tier(page, /^Balanced/)).toHaveAttribute(
      'aria-description',
      /Filter claude-haiku-5-5 · Rating claude-sonnet-5-5 · Prepare claude-opus-5-5 · expected$/,
    );
    await page.getByRole('radio', { name: /^Economy/ }).check();
    await page.getByRole('button', { name: 'Save', exact: true }).click();
    await expect(page.getByText('Saved.', { exact: true })).toBeVisible();

    await page.reload();
    await expect(page.getByRole('radio', { name: /^Economy/ })).toBeChecked();
    await expectAccessible(page, 'app-ai-page');
  });

  test('a saved key is checked and gives the tiers their models', async ({ page }) => {
    await open(page);

    await saveKey(page, KEY);

    await expect(result(page)).toContainText('Accepted · models: 4');
    await expect(page.locator('app-ai-key-card')).toContainText('Set · …Xq7d');
    await expect(tier(page, /^Balanced/)).not.toHaveAttribute('aria-description', /expected/);
    await expect(tier(page, /^Economy/).locator('.mods')).toHaveText('Haiku 5.5');
    await expect(tier(page, /^Economy/)).toHaveAttribute(
      'aria-description',
      /Filter claude-haiku-5-5 · Rating claude-haiku-5-5 · Prepare claude-sonnet-5-5$/,
    );
    await expect(tier(page, /^Balanced/).locator('.mods')).toHaveText('Haiku 5.5 · Sonnet 5.5');
    await expect(tier(page, /^Better/).locator('.mods')).toHaveText('Sonnet 5.5 · Opus 5.5');
    await expect(tier(page, /^Better/)).toHaveAttribute(
      'aria-description',
      /Filter claude-sonnet-5-5 · Rating claude-opus-5-5 · Prepare claude-opus-5-5$/,
    );
    await expect(page.getByRole('textbox', { name: 'API key', exact: true })).toHaveCount(0);
  });

  test('does not store a key the provider refuses', async ({ page }) => {
    await open(page);
    const field = page.getByRole('textbox', { name: 'API key', exact: true });

    await field.fill(REFUSED_KEY);
    await field.press('Enter');

    await expect(keyError(page)).toHaveText(REFUSAL);
    await expect(field).toBeFocused();
    await expect(field).toHaveValue(REFUSED_KEY);
    await expect(field).toHaveAttribute('aria-invalid', 'true');
    await expect(field).toHaveAccessibleDescription(new RegExp(`^${REFUSAL}`));
    await expectAccessible(page, 'app-ai-page');
    await page.reload();
    await expect(field).toBeVisible();
    await expect(page.locator('app-ai-key-card')).not.toContainText('Set ·');
    await expect(tier(page, /^Balanced/)).toHaveAttribute('aria-description', /expected$/);
  });

  test('keeps the earlier key when its replacement is refused', async ({ page }) => {
    await open(page);
    await saveKey(page, KEY);
    await expect(result(page)).toContainText('Accepted · models: 4');

    await page.getByRole('button', { name: 'Replace' }).click();
    await page.getByLabel('New API key').fill(REFUSED_KEY);
    await page.getByRole('button', { name: 'Save key' }).click();
    await expect(keyError(page)).toHaveText(REFUSAL);
    await expect(page.getByLabel('New API key')).toHaveValue(REFUSED_KEY);
    await page.getByRole('button', { name: 'Cancel' }).click();

    await expect(page.getByRole('button', { name: 'Replace' })).toBeFocused();
    await expect(page.locator('app-ai-key-card')).toContainText('Set · …Xq7d');
    await expect(result(page)).toContainText('Accepted · models: 4');
    await page.reload();
    await expect(page.locator('app-ai-key-card')).toContainText('Set · …Xq7d');
  });

  test('stores a key it cannot ask the provider about and says so', async ({ page }) => {
    await open(page);

    await saveKey(page, 'sk-ant-e2e-invented-offline');

    await expect(result(page)).toHaveText(
      'The key is saved but not checked: Anthropic could not be reached. “Check key” checks it.',
    );
    await expect(page.getByRole('button', { name: 'Check key' })).toBeFocused();
    await expect(page.getByText('Models not confirmed yet.')).toBeVisible();
    await expectAccessible(page, 'app-ai-page');
  });

  test('names the model a tier stands in for', async ({ page }) => {
    await open(page);

    await saveKey(page, 'sk-ant-e2e-invented-fallback');

    await expect(tier(page, /^Balanced/).locator('.mods')).toHaveText('Haiku 5.5 · Sonnet 5');
    await expect(tier(page, /^Balanced/).locator('.instead')).toHaveText(
      'instead of Sonnet 5.5: not available to this key',
    );
  });

  test('names the models the server does not know and offers them under Manual', async ({
    page,
  }) => {
    await open(page);
    await saveKey(page, 'sk-ant-e2e-invented-newmodel');
    await expect(
      page.getByText('Anthropic offers models the server does not know yet: Claude Sonnet 5.7.'),
    ).toBeVisible();

    await page.getByRole('radio', { name: /^Better/ }).check();
    await page.getByRole('radio', { name: /^Manual/ }).check();

    await expect(page.getByLabel('Fast model: filter, places, translation')).toHaveValue(
      'claude-sonnet-5-5',
    );
    await expect(page.getByLabel('Strong model: rating, company briefs')).toHaveValue(
      'claude-opus-5-5',
    );
    await page.getByLabel('Strong model: rating, company briefs').selectOption('claude-sonnet-5-7');
    await expect(page.locator('label.manualrow')).toContainText('— price unknown');
    await expectAccessible(page, 'app-ai-page');
  });

  test('leaves the tiers inactive when none of their models is available', async ({ page }) => {
    await open(page);

    await saveKey(page, 'sk-ant-e2e-invented-nomodel');

    await expect(page.getByRole('radio', { name: /^Economy/ })).toBeDisabled();
    await expect(tier(page, /^Better/)).toContainText('no model available');
    await expect(
      page.getByText('None of the models the server knows is available to this key.'),
    ).toBeVisible();
  });

  test('says when the estimate of the choice is above the limit of a run', async ({ page }) => {
    await open(page);

    await page.getByRole('radio', { name: /^Balanced/ }).check();
    await page.getByLabel(COST_LIMIT).fill('3');
    await expect(page.getByText('a run stops at its limit of $3.00')).toBeVisible();
    await page.getByLabel('Company briefs (web search)').uncheck();

    await expect(page.getByText('a run stops at its limit')).toHaveCount(0);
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

  test('says the spend of the last 30 days in the foot', async ({ page, request }) => {
    await open(page);
    await expect(foot(page)).toContainText('Last 30 days: no runs.');

    await evaluatedOnce(request);
    await open(page);

    await expect(foot(page)).toContainText(/Last 30 days: \$\d+\.\d\d, 1 run\./);
    await expect(foot(page).locator('.what')).toHaveAttribute(
      'aria-description',
      /the bill is in the Anthropic console/,
    );
  });

  test('deletes the key after the question', async ({ page }) => {
    await open(page);
    await saveKey(page, KEY);
    await expect(result(page)).toContainText('Accepted');

    await page.getByRole('button', { name: 'Delete' }).click();
    await expect(page.getByRole('alertdialog', { name: 'Delete the API key?' })).toBeVisible();
    await expectAccessible(page, 'app-ai-page');
    await page.getByRole('alertdialog').getByRole('button', { name: 'Delete' }).click();

    await expect(page.getByText('The key is deleted.')).toBeVisible();
    await expect(page.getByRole('textbox', { name: 'API key', exact: true })).toBeFocused();
  });

  test('says the settings could not be read and offers Retry', async ({ page }) => {
    await page.route('**/api/model/choices', (route) => route.abort());
    await page.goto('/settings/ai');

    await expect(page.getByRole('alert')).toContainText('Could not read the settings of AI');
    await expectAccessible(page, 'app-ai-page');
    await page.unroute('**/api/model/choices');
    await page.getByRole('button', { name: 'Retry' }).click();

    await expect(page.getByRole('radio', { name: /^Balanced/ })).toBeVisible();
  });

  test.describe('on a phone', () => {
    test.use({ viewport: { width: 390, height: 1700 } });

    test('does not scroll sideways', async ({ page }) => {
      await open(page);
      await saveKey(page, 'sk-ant-e2e-invented-fallback');
      await expect(result(page)).toContainText('Accepted');
      await expect(tier(page, /^Better/)).toContainText('instead of');
      await page.getByRole('radio', { name: /^Manual/ }).check();
      await withoutBubble(page);

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-ai-page');
      await expect(page).toHaveScreenshot('ai-phone.png', {
        mask: await dayMasks(page, {
          'app-ai-key-card .key-line > span:first-child': 220,
          'app-ai-key-card .result': 300,
        }),
      });
    });

    test('the foot with the spend looks as agreed', async ({ page, request }) => {
      await evaluatedOnce(request);
      await open(page);
      await expect(foot(page)).toContainText('1 run');

      await expect(foot(page)).toHaveScreenshot('ai-foot-phone.png');
      await expectAccessible(page, 'app-ai-page');
    });
  });

  for (const theme of ['light', 'dark'] as const) {
    test.describe(`${theme} theme`, () => {
      test.use({ colorScheme: theme, viewport: { width: 1440, height: 1500 } });

      test('looks as agreed', async ({ page }) => {
        await open(page);
        await saveKey(page, KEY);
        await expect(result(page)).toContainText('Accepted');
        await expect(tier(page, /^Better/)).not.toContainText('expected');
        await page.getByRole('radio', { name: /^Better/ }).check();
        await withoutBubble(page);

        await expect(page).toHaveScreenshot(`ai-${theme}.png`, {
          mask: await dayMasks(page, {
            'app-ai-key-card .key-line > span:first-child': 260,
            'app-ai-key-card .result': 360,
          }),
        });
        await expectAccessible(page, 'app-ai-page');
      });

      test('limit errors keep the fields on one line', async ({ page }) => {
        await open(page);

        await page.getByLabel('Up to … vacancies a step').fill('1.5');
        await page.getByLabel(COST_LIMIT).fill('-1');

        await expect(page.locator('#ai-cost-error')).toBeVisible();
        await expect(page.locator('app-ai-page .limits')).toHaveScreenshot(
          `ai-limits-errors-${theme}.png`,
        );
        await expectAccessible(page, 'app-ai-page');
      });
    });
  }
});
