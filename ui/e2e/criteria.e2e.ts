import { type Page } from '@playwright/test';
import { dayMasks, expect, expectAccessible, SERVER, test } from './fixtures';

/** Settings → Criteria on the example preset. */
function part(page: Page, name: string) {
  return page.locator(`section[aria-label="${name}"]`);
}

test.describe('Settings, criteria', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/settings/criteria');
    await expect(page.getByRole('heading', { name: 'Criteria' })).toBeVisible();
  });

  test('reads in lines; Enter opens a line in place, Esc cancels, focus goes back', async ({
    page,
  }) => {
    const language = part(page, 'Hard rules').getByRole('button', { name: /^Language/ });
    await language.focus();
    await page.keyboard.press('Enter');

    const name = page.getByRole('group', { name: 'Edit Language' }).getByLabel('Name');
    await expect(name).toBeFocused();
    await name.fill('Languages');
    await page.keyboard.press('Escape');

    await expect(page.getByRole('group', { name: 'Edit Language' })).toHaveCount(0);
    await expect(language).toBeFocused();
    await expect(page.getByRole('region', { name: 'Unsaved changes of the criteria' })).toHaveCount(
      0,
    );
  });

  test('a change, a new rule and a removal save as a new version', async ({ page, request }) => {
    await part(page, 'Minuses')
      .getByRole('button', { name: /^Company red flag/ })
      .click();
    await page.getByRole('group', { name: /^Edit/ }).getByLabel('Weight').fill('4');
    await page.getByRole('button', { name: 'Done' }).click();
    await expect(part(page, 'Minuses').locator('button.line').first()).toContainText('−4');

    await part(page, 'Hard rules').getByRole('button', { name: '+ Add a rule' }).click();
    const fields = page.getByRole('group', { name: /^Edit/ });
    await fields.getByLabel('Name').fill('Visa');
    await fields.getByLabel('Rejects when').fill('A work permit is required and not offered');
    await page.getByRole('heading', { name: 'Criteria' }).click();

    await part(page, 'Hard rules')
      .getByRole('button', { name: /^Domain/ })
      .click();
    await page.getByRole('button', { name: 'Remove' }).click();
    await expect(page.getByRole('button', { name: 'Undo removing Domain' })).toBeFocused();

    const bar = page.getByRole('region', { name: 'Unsaved changes of the criteria' });
    await expect(bar).toContainText('3 unsaved changes');
    await expect(bar).toContainText('1 changed, 1 new, 1 removed, from version 1');
    await expectAccessible(page, 'app-criteria-page');

    await bar.getByRole('button', { name: 'Save as version 2' }).click();
    await page.getByRole('button', { name: 'Save and evaluate again' }).click();
    await expect(page.getByText(/^Saved as version 2\./)).toBeVisible();
    await expect(bar).toHaveCount(0);
    await page
      .getByRole('navigation', { name: 'Settings' })
      .getByRole('button', { name: /Sources/ })
      .click();
    await expect(page).toHaveURL(/\/settings\/sources$/);

    const saved = await (await request.get(`${SERVER}/api/criteria`)).json();
    expect(saved.version).toBe(2);
    expect(saved.hardRules.map((rule: { key: string }) => rule.key)).toContain('visa');
    expect(saved.hardRules.map((rule: { key: string }) => rule.key)).not.toContain('domain');
  });

  test('picks and clears the countries a rule allows', async ({ page }) => {
    const language = part(page, 'Hard rules').getByRole('button', { name: /^Language/ });
    const countries = page.getByRole('group', { name: 'Allowed countries, optional' });
    const save = async (version: number) => {
      await page.getByRole('button', { name: `Save as version ${version}` }).click();
      await page
        .getByRole('group', { name: 'Save the criteria' })
        .locator('button.primary')
        .click();
      await expect(page.getByText(new RegExp(`^Saved as version ${version}\\.`))).toBeVisible();
      await page.reload();
    };

    await language.click();
    await countries.getByRole('button', { name: 'Switzerland' }).click();
    await page.getByRole('button', { name: 'Done' }).click();
    await save(2);

    await expect(language).toContainText('Allowed countries: Switzerland');
    await language.click();
    const switzerland = countries.getByRole('button', { name: 'Switzerland' });
    await expect(switzerland).toHaveAttribute('aria-pressed', 'true');
    await switzerland.click();
    await page.getByRole('button', { name: 'Done' }).click();
    await save(3);

    await expect(language).toBeVisible();
    await expect(language).not.toContainText('Allowed countries');
  });

  test('asks before leaving with unsaved changes and keeps them on Cancel', async ({ page }) => {
    await part(page, 'Pluses').locator('button.line').first().click();
    await page.getByRole('group', { name: /^Edit/ }).getByLabel('Weight').fill('9');
    await page.getByRole('heading', { name: 'Criteria' }).click();
    const sources = page.getByRole('navigation', { name: 'Settings' }).getByRole('button', {
      name: /Sources/,
    });

    await sources.click();
    const question = page.getByRole('alertdialog', { name: 'Discard 1 unsaved change?' });
    await expect(question.getByRole('button', { name: 'Cancel' })).toBeFocused();
    await question.getByRole('button', { name: 'Cancel' }).click();
    await expect(question).toHaveCount(0);
    await expect(page).toHaveURL(/\/settings\/criteria$/);
    await expect(
      page.getByRole('region', { name: 'Unsaved changes of the criteria' }),
    ).toContainText('1 unsaved change');

    await sources.click();
    await question.getByRole('button', { name: 'Discard' }).click();
    await expect(page).toHaveURL(/\/settings\/sources$/);
  });

  test('lets the browser ask before the tab closes with unsaved changes', async ({ page }) => {
    await part(page, 'Pluses').locator('button.line').first().click();
    await page.getByRole('group', { name: /^Edit/ }).getByLabel('Weight').fill('9');
    await page.getByRole('heading', { name: 'Criteria' }).click();

    const asked: string[] = [];
    page.once('dialog', (dialog) => {
      asked.push(dialog.type());
      void dialog.dismiss();
    });
    await page.close({ runBeforeUnload: true });
    await expect.poll(() => asked).toEqual(['beforeunload']);
    await expect(page.getByRole('heading', { name: 'Criteria' })).toBeVisible();
  });

  test.describe('on a phone', () => {
    test.use({ viewport: { width: 390, height: 844 } });

    test('stacks the hard rules and does not scroll sideways', async ({ page }) => {
      await part(page, 'Hard rules')
        .getByRole('button', { name: /^Office/ })
        .click();
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-criteria-page');
      await expect(page).toHaveScreenshot('criteria-phone.png', {
        mask: [page.locator('.screen-head p')],
      });
    });

    test('picks the countries of an open rule without scrolling sideways', async ({ page }) => {
      await part(page, 'Hard rules')
        .getByRole('button', { name: /^Office/ })
        .click();
      const countries = page.getByRole('group', { name: 'Allowed countries, optional' });
      await countries.getByRole('button', { name: 'Switzerland' }).click();
      await countries.getByRole('button', { name: 'Spain' }).click();

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      const chip = await countries.getByRole('button', { name: 'Spain' }).boundingBox();
      expect(chip?.height).toBeGreaterThanOrEqual(40);
      await expectAccessible(page, 'app-criteria-page');
      await expect(page.getByRole('group', { name: 'Edit Office' })).toHaveScreenshot(
        'criteria-countries-phone.png',
      );
    });
  });

  for (const theme of ['light', 'dark'] as const) {
    test.describe(`${theme} theme`, () => {
      test.use({ colorScheme: theme, viewport: { width: 1440, height: 1900 } });

      test('looks as agreed', async ({ page }) => {
        await part(page, 'Minuses').locator('button.line').first().click();
        await page.getByRole('group', { name: /^Edit/ }).getByLabel('Weight').fill('2');
        await page.getByRole('heading', { name: 'Criteria' }).click();
        await expect(page).toHaveScreenshot(`criteria-${theme}.png`, {
          mask: await dayMasks(page, { 'app-criteria-page .screen-head p': 600 }),
        });
        await expectAccessible(page, 'app-criteria-page');
      });
    });
  }
});
