import { expect, expectAccessible, SERVER, test } from './fixtures';

/** The runs `E2eRuns` stores include a LinkedIn run the site stopped with its check three times in a row. */
test.describe('Collect, a throttled run', () => {
  test('reads as a warning with the site check named', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    await page.goto('/collect/runs');

    const row = page
      .locator('app-runs-page app-run-list li.row')
      .filter({ hasText: 'LinkedIn stopped by the site check' });
    await expect(row.locator('app-status-icon .st')).toHaveClass(/\bwarn\b/);
    await expect(row.locator('app-status-icon')).toContainText('Finished with a problem');

    await row.getByRole('button').click();
    const pane = page.locator('app-runs-page [pane]');
    await expect(pane).toContainText('Stopped by the site check');
    await expect(pane).toContainText("LinkedIn: LinkedIn search 'Java' page 0: HTTP 429");
    await expectAccessible(page, 'app-runs-page');
  });
});
