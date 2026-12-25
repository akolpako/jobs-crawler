import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/**
 * A save refused because another tab saved first: the typed text stays, and is put on top of what that tab stored.
 * And where the keyboard goes after Save and Discard.
 */
async function savedElsewhere<T extends object>(
  request: APIRequestContext,
  path: string,
  change: (stored: T) => T,
): Promise<void> {
  const stored: T = await (await request.get(`${SERVER}${path}`)).json();
  const response = await request.put(`${SERVER}${path}`, { data: change(stored) });
  expect(response.ok()).toBe(true);
}

async function stored<T>(request: APIRequestContext, path: string): Promise<T> {
  return (await request.get(`${SERVER}${path}`)).json();
}

interface Titles {
  titleRules: { pass: string[]; fail: string[] };
}

interface Plan {
  limits: { costUsd: number; vacanciesPerStage: number };
  tasks: { task: string; choice: string; tier: string | null }[];
}

interface Company {
  id: string;
  name: string;
  aliases: string[];
  blocked: object | null;
  watch: boolean;
  target: object | null;
  version: number;
}

interface Proposal {
  id: string;
  change: { target: string };
}

interface Criteria {
  version: number;
  notes: string;
  hardRules: { key: string; fail: string | null }[];
}

/** The line of the refusal, in view and focused, so it is seen and read wherever Save was pressed. */
async function expectRefusal(page: Page, text: string): Promise<Locator> {
  const line = page.locator('app-save-conflict');
  await expect(line).toContainText(text);
  await expect(line).toBeInViewport({ ratio: 1 });
  await expect(line).toBeFocused();
  return line;
}

async function press(button: Locator): Promise<void> {
  await button.focus();
  await button.press('Enter');
}

const reload = (line: Locator) => line.getByRole('button', { name: 'Reload and keep my changes' });

test('the title filter keeps the typed words and puts them on the other save', async ({
  page,
  request,
}) => {
  await page.goto('/settings/title-rules');
  const pass = page.getByRole('textbox', { name: /^Pass words/ });
  const fail = page.getByRole('textbox', { name: /^Fail words/ });
  await pass.fill(`${await pass.inputValue()}\nkotlin`);
  await savedElsewhere<Titles>(request, '/api/settings', (settings) => ({
    ...settings,
    titleRules: {
      ...settings.titleRules,
      fail: [...settings.titleRules.fail, 'trainee'],
    },
  }));

  await press(page.getByRole('button', { name: 'Save', exact: true }));
  const line = await expectRefusal(page, 'Settings changed since it was read');
  await expect(pass).toHaveValue(/\nkotlin$/);
  await expectAccessible(page, 'app-title-rules-page');

  await press(reload(line));
  await expect(page.getByText(/^The stored version is loaded with your/)).toBeFocused();
  await expect(pass).toHaveValue(/\nkotlin$/);
  await expect(fail).toHaveValue(/\ntrainee$/);

  await press(page.getByRole('button', { name: 'Save', exact: true }));
  await expect(page.getByText('Saved. The next collection applies')).toBeFocused();
  const settings = await stored<Titles>(request, '/api/settings');
  expect(settings.titleRules.pass).toContain('kotlin');
  expect(settings.titleRules.fail).toContain('trainee');

  await pass.fill('java');
  await press(page.getByRole('button', { name: 'Discard' }));
  await expect(page.getByRole('heading', { name: 'Title filter' })).toBeFocused();
});

/** Holds the answers to saves of the settings until the returned function is called; counts the saves sent. */
async function holdSettingsSave(page: Page): Promise<{ release: () => void; sent: string[] }> {
  const sent: string[] = [];
  let release: (() => void) | undefined;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/api/settings', async (route) => {
    if (route.request().method() !== 'PUT') return route.fallback();
    sent.push(route.request().url());
    await held;
    return route.fallback();
  });
  return { release: () => release?.(), sent };
}

test.describe('the focus of a save', () => {
  const save = (page: Page) => page.getByRole('button', { name: 'Save', exact: true });
  const discard = (page: Page) => page.getByRole('button', { name: 'Discard' });

  test('stays on Save of the title filter while the save runs and after it', async ({ page }) => {
    const { release, sent } = await holdSettingsSave(page);
    await page.goto('/settings/title-rules');
    const pass = page.getByRole('textbox', { name: /^Pass words/ });
    await pass.fill(`${await pass.inputValue()}\nkotlin`);

    await press(save(page));
    await press(save(page));

    await expect(save(page)).toHaveAttribute('aria-busy', 'true');
    await expect(save(page)).toHaveAttribute('aria-disabled', 'true');
    await expect(save(page)).not.toHaveAttribute('disabled');
    await expect(discard(page)).toHaveAttribute('aria-busy', 'true');
    await expect(save(page)).toBeFocused();
    expect(sent).toHaveLength(1);
    release();
    await expect(page.getByText('Saved. The next collection applies')).toBeFocused();
  });

  test('stays in the save bar of the title filter after a 409', async ({ page, request }) => {
    const { release, sent } = await holdSettingsSave(page);
    await page.goto('/settings/title-rules');
    const pass = page.getByRole('textbox', { name: /^Pass words/ });
    await pass.fill(`${await pass.inputValue()}\nkotlin`);
    await savedElsewhere<Titles>(request, '/api/settings', (settings) => ({
      ...settings,
      titleRules: { ...settings.titleRules, fail: [...settings.titleRules.fail, 'trainee'] },
    }));

    await press(save(page));
    await expect(save(page)).toBeFocused();
    release();

    await expectRefusal(page, 'Settings changed since it was read');
    await expect(page.locator('app-save-bar :focus')).toHaveCount(1);
    await expect(pass).toHaveValue(/\nkotlin$/);
    expect(sent).toHaveLength(1);
  });
});

test('the refusal stays when the typed words are undone', async ({ page, request }) => {
  await page.goto('/settings/title-rules');
  const pass = page.getByRole('textbox', { name: /^Pass words/ });
  const typed = await pass.inputValue();
  await pass.fill(`${typed}\nkotlin`);
  await savedElsewhere<Titles>(request, '/api/settings', (settings) => ({
    ...settings,
    titleRules: { ...settings.titleRules, fail: [...settings.titleRules.fail, 'trainee'] },
  }));
  await press(page.getByRole('button', { name: 'Save', exact: true }));
  const line = await expectRefusal(page, 'Settings changed since it was read');

  await pass.fill(typed);

  await expect(page.getByRole('button', { name: 'Save', exact: true })).toBeHidden();
  await press(reload(line));
  await expect(page.getByText(/^The stored version is loaded\./)).toBeFocused();
  await expect(page.getByRole('textbox', { name: /^Fail words/ })).toHaveValue(/\ntrainee$/);
});

test('the criteria keep the typed text and put it on the other save', async ({ page, request }) => {
  await page.goto('/settings/criteria');
  const rules = page.locator('section[aria-label="Hard rules"]');
  await rules.getByRole('button', { name: /^Office/ }).click();
  const fields = page.getByRole('group', { name: /^Edit/ });
  await fields.getByLabel('Rejects when').fill('Five office days a week');
  await page.getByRole('button', { name: 'Done' }).click();
  await savedElsewhere<Criteria>(request, '/api/criteria?reevaluate=false', (criteria) => ({
    ...criteria,
    notes: 'Saved in another tab.',
  }));

  await press(page.getByRole('button', { name: 'Save as version 2' }));
  await press(page.getByRole('button', { name: 'Save and evaluate again' }));
  const line = await expectRefusal(page, 'Criteria changed since they were read');
  await expect(rules).toContainText('Five office days a week');
  await expectAccessible(page, 'app-criteria-page');

  await press(reload(line));
  await expect(page.getByText(/^The stored version is loaded with your/)).toBeFocused();
  await expect(rules).toContainText('Five office days a week');
  await expect(page.locator('section[aria-label="Notes for the agent"]')).toContainText(
    'Saved in another tab.',
  );

  await press(page.getByRole('button', { name: 'Save as version 3' }));
  await press(page.getByRole('button', { name: 'Save and evaluate again' }));
  await expect(page.getByText(/^Saved as version 3\./)).toBeFocused();
  const criteria = await stored<Criteria>(request, '/api/criteria');
  expect(criteria.notes).toBe('Saved in another tab.');
  expect(criteria.hardRules.find((rule) => rule.key === 'office')?.fail).toBe(
    'Five office days a week',
  );
});

for (const [width, height] of [
  [1440, 900],
  [390, 844],
]) {
  test.describe(`at ${width}px`, () => {
    test.use({ viewport: { width, height }, colorScheme: width < 900 ? 'dark' : 'light' });

    test('AI shows the refusal in view and keeps the choice', async ({ page, request }) => {
      const key = { key: 'sk-ant-e2e-invented-0000-Xq7d' };
      expect((await request.put(`${SERVER}/api/model/key`, { data: key })).ok()).toBe(true);
      const economy = page.getByRole('button', { name: 'Economy', exact: true });
      await page.goto('/settings/ai');
      await economy.click();
      await savedElsewhere<Plan>(request, '/api/model/plan', (plan) => ({
        ...plan,
        limits: { ...plan.limits, vacanciesPerStage: 55 },
      }));

      await press(page.getByRole('button', { name: 'Save', exact: true }));
      const line = await expectRefusal(page, 'AI settings changed since they were read');
      await expect(economy).toHaveAttribute('aria-pressed', 'true');
      await expectAccessible(page, 'app-ai-page');

      await press(reload(line));
      await expect(page.getByText(/^The stored version is loaded with your/)).toBeFocused();
      await expect(page.getByText(/^The stored version is loaded with your/)).toBeInViewport();
      await expect(page.getByLabel('Up to … vacancies a step')).toHaveValue('55');

      await press(page.getByRole('button', { name: 'Save', exact: true }));
      await expect(page.getByText('Saved.', { exact: true })).toBeFocused();
      await expect(page.getByText('Saved.', { exact: true })).toBeInViewport();
      const saved = await stored<Plan>(request, '/api/model/plan');
      expect(saved.limits.vacanciesPerStage).toBe(55);
      expect(saved.tasks.map((task) => task.tier)).toEqual(Array(8).fill('economy'));

      await page.getByRole('button', { name: 'Better', exact: true }).click();
      await press(page.getByRole('button', { name: 'Discard' }));
      await expect(page.getByRole('heading', { name: 'AI', exact: true })).toBeFocused();
    });

    test('a company keeps the typed name and puts it on the other save', async ({
      page,
      request,
    }) => {
      const companies = await stored<Company[]>(request, '/api/companies');
      const company = companies.find((it) => it.name === 'Helvetic Payments AG')!;
      await page.goto(`/companies?id=${company.id}`);
      const form = page.getByRole('form', { name: 'Your marks of the company' });
      const name = form.getByRole('textbox', { name: 'Name', exact: true });
      await name.fill('Helvetic Payments Group');
      const elsewhere = await request.put(`${SERVER}/api/companies/${company.id}`, {
        data: { ...company, aliases: [...company.aliases, 'HPG'] },
      });
      expect(elsewhere.ok()).toBe(true);

      await press(form.getByRole('button', { name: 'Save', exact: true }));
      const line = await expectRefusal(page, 'The company changed since you opened it.');
      await expect(name).toHaveValue('Helvetic Payments Group');
      await expectAccessible(page, 'app-companies-page');

      await press(reload(line));
      await expect(page.getByText(/^The stored version is loaded with your/)).toBeFocused();
      await expect(name).toHaveValue('Helvetic Payments Group');
      await expect(form.getByRole('textbox', { name: /^Aliases/ })).toHaveValue(/(^|\n)HPG$/);

      await press(form.getByRole('button', { name: 'Save', exact: true }));
      await expect(page.getByText('Saved.', { exact: false })).toBeVisible();
      const after = await stored<Company[]>(request, '/api/companies');
      const saved = after.find((it) => it.id === company.id)!;
      expect(saved.name).toBe('Helvetic Payments Group');
      expect(saved.aliases).toContain('HPG');
    });

    test('a proposal keeps the typed reason when it was answered meanwhile', async ({
      page,
      request,
    }) => {
      expect((await request.post(`${SERVER}/e2e/proposals`)).status()).toBe(204);
      const waiting = await stored<Proposal[]>(request, '/api/rule-proposals?status=pending');
      const titleWord = waiting.find((it) => it.change.target === 'title_pass')!;
      await page.goto('/settings/proposals');
      const card = page.locator(
        'app-proposal-card section[aria-label="Remove “fullstack” from the pass words"]',
      );
      await card.getByRole('button', { name: 'Reject…' }).click();
      const reason = card.getByRole('textbox');
      await reason.fill('Ask again after the next 20 titles');
      const elsewhere = await request.post(
        `${SERVER}/api/rule-proposals/${titleWord.id}/decision`,
        { data: { decision: 'rejected', reason: 'Not now' } },
      );
      expect(elsewhere.ok()).toBe(true);

      await press(card.getByRole('button', { name: 'Reject', exact: true }));
      const line = await expectRefusal(page, 'This proposal changed meanwhile');
      await expect(reason).toHaveValue('Ask again after the next 20 titles');
      await expectAccessible(page, 'app-proposals-page');

      await press(reload(line));
      await expect(card).toContainText('your reason was not saved');
      await expect(reason).toHaveValue('Ask again after the next 20 titles');
      await expect(reason).toBeFocused();
      await expectAccessible(page, 'app-proposals-page');
    });
  });
}

test('the schedule keeps the focus after Save and Discard', async ({ page }) => {
  await page.goto('/settings/schedule');
  const zone = page.getByRole('textbox', { name: 'Time zone' });

  await zone.fill('Europe/Berlin');
  await press(page.getByRole('button', { name: 'Save', exact: true }));
  await expect(page.getByText(/^Saved\./)).toBeFocused();

  await zone.fill('Europe/Vienna');
  await press(page.getByRole('button', { name: 'Discard' }));
  await expect(page.getByRole('heading', { name: 'Schedule' })).toBeFocused();
  await expect(zone).toHaveValue('Europe/Berlin');
});
