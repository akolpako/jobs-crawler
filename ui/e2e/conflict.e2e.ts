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

interface Models {
  tier: string;
  briefs: boolean;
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
      await savedElsewhere<Models>(request, '/api/model/settings', (models) => models);
      await page.goto('/settings/ai');
      await page.getByRole('radio', { name: /^Economy/ }).check();
      await savedElsewhere<Models>(request, '/api/model/settings', (models) => ({
        ...models,
        briefs: false,
      }));

      await press(page.getByRole('button', { name: 'Save', exact: true }));
      const line = await expectRefusal(page, 'AI settings changed since they were read');
      await expect(page.getByRole('radio', { name: /^Economy/ })).toBeChecked();
      await expectAccessible(page, 'app-ai-page');

      await press(reload(line));
      await expect(page.getByText(/^The stored version is loaded with your/)).toBeFocused();
      await expect(page.getByText(/^The stored version is loaded with your/)).toBeInViewport();
      await expect(page.getByRole('switch', { name: /^Company briefs/ })).not.toBeChecked();

      await press(page.getByRole('button', { name: 'Save', exact: true }));
      await expect(page.getByText('Saved.', { exact: true })).toBeFocused();
      await expect(page.getByText('Saved.', { exact: true })).toBeInViewport();
      expect(await stored<Models>(request, '/api/model/settings')).toMatchObject({
        tier: 'economy',
        briefs: false,
      });

      await page.getByRole('radio', { name: /^Better/ }).check();
      await press(page.getByRole('button', { name: 'Discard' }));
      await expect(page.getByRole('heading', { name: 'AI', exact: true })).toBeFocused();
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
