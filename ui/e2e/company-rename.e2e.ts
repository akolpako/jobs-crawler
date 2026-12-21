import { expect, expectAccessible, test } from './fixtures';

test.describe('Renaming a company', () => {
  test('keeps the old name as an alias and shows it on the vacancy as the name of the site', async ({
    page,
  }) => {
    await page.goto('/companies');
    await page.getByRole('row', { name: /Helvetic Payments AG/ }).click();
    const form = page.getByRole('form', { name: 'Your marks of the company' });
    const name = form.getByRole('textbox', { name: 'Name', exact: true });
    const aliases = form.getByRole('textbox', { name: /^Aliases/ });
    await expect(page.locator('#company-rename-hint')).toHaveCount(0);

    await name.fill('Helvetic Payments Group');
    await expect(name).toHaveAccessibleDescription(/^The old name stays as an alias/);
    await expectAccessible(page, 'app-companies-page');
    await form.getByRole('button', { name: 'Save', exact: true }).click();

    await expect(page.getByText('Saved.', { exact: false })).toBeVisible();
    await expect(aliases).toHaveValue(/(^|\n)Helvetic Payments AG$/);
    await expect(page.locator('#company-rename-hint')).toHaveCount(0);

    await page.locator('app-companies-page [pane] app-data-table a').first().click();
    const head = page.locator('app-vacancy-page .pane-head');
    await expect(head.getByRole('link', { name: 'Helvetic Payments Group' })).toBeVisible();
    await expect(head.locator('.posted')).toHaveText('On the site: Helvetic Payments AG');
    await expectAccessible(page, 'app-vacancy-page');
  });

  test('says nothing on a vacancy whose site wrote the name of the record', async ({ page }) => {
    await page.goto('/companies');
    await page.getByRole('row', { name: /Helvetic Payments AG/ }).click();
    await page.locator('app-companies-page [pane] app-data-table a').first().click();

    await expect(page.locator('app-vacancy-page .pane-head h1')).toBeVisible();
    await expect(page.locator('app-vacancy-page .posted')).toHaveCount(0);
  });
});
