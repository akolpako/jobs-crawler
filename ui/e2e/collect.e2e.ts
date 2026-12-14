import {
  expect,
  expectAccessible,
  layoutShifts,
  lowControls,
  scrollsSideways,
  SERVER,
  shiftScore,
  speaking,
  test,
} from './fixtures';

const PHONE = { width: 390, height: 844 };

/** The runs `E2eRuns` stores include a LinkedIn run the site stopped with its check three times in a row. */
test.describe('Collect, runs', () => {
  test.beforeEach(async ({ request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
  });

  test('a throttled run says once what stopped it, with the fix', async ({ page }) => {
    await page.goto('/collect/runs');

    const row = page.locator('app-runs-page app-run-list li.row').filter({ hasText: '6 new' });
    await expect(row.locator('app-status-icon .st')).toHaveClass(/\bwarn\b/);
    await expect(row.locator('.sub')).toHaveText('6 new');

    await row.locator('.runrow').click();
    const pane = page.locator('app-runs-page [pane]');
    await expect(pane.locator('app-attention li')).toHaveCount(1);
    await expect(pane.locator('app-attention li .text')).toHaveText(
      'LinkedIn stopped: the site showed its check every time.',
    );
    await expect(pane.getByRole('link', { name: 'Source settings' })).toHaveAttribute(
      'href',
      '/settings/sources',
    );
    await expectAccessible(page, 'app-runs-page');
  });

  test('a start of two sources has their total and leaves zeros empty', async ({ page }) => {
    await page.goto('/collect/runs');

    const pane = page.locator('app-runs-page [pane]');
    await expect(pane.locator('thead th')).toHaveText([
      'Source',
      'Found',
      'New',
      'Filtered',
      'Merged',
      'Fully loaded',
      'Requests',
    ]);
    await expect(pane.locator('tbody tr').last().locator('td')).toHaveText([
      'Total',
      '141',
      '35',
      '10',
      '',
      '33',
      '48',
    ]);
  });
});

test.describe('Collect on a phone', () => {
  test.use({ viewport: PHONE });

  for (const [view, ready] of [
    ['runs', 'app-run-list li'],
    ['raw', 'app-data-table tbody tr'],
    ['duplicates', 'app-duplicate-list ol.rows > li'],
  ] as const) {
    test(`moves nothing once its reads answer: ${view}`, async ({ page, request }) => {
      expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
      await page.goto(`/collect/${view}`);
      await expect(page.locator(ready).first()).toBeVisible();

      const shifts = await layoutShifts(page);
      expect(shiftScore(shifts), shifts.join('\n')).toBeLessThan(0.005);
    });
  }

  for (const language of ['en', 'ru', 'de'] as const) {
    test(`the view tabs are 40px tall and all on the screen, ${language}`, async ({ page }) => {
      await speaking(page, language);
      await page.goto('/collect/duplicates');
      const tabs = page.locator('app-collect-page app-screen-nav');
      await expect(tabs.locator('.tab')).toHaveCount(3);

      expect(await lowControls(tabs)).toEqual([]);
      expect(await scrollsSideways(tabs.locator('.tab').first())).toBe(false);
    });
  }

  test('the link to all new vacancies of a run is 40px tall', async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    // The stored runs brought no vacancies of their own, so the new ones of a run are those of the worker's data.
    await page.route('**/api/vacancies?*launchId=*', async (route) => {
      const url = new URL(route.request().url());
      url.searchParams.delete('launchId');
      await route.fulfill({ response: await route.fetch({ url: url.href }) });
    });
    await page.goto('/collect/runs');
    const row = page.locator('app-run-list li.row').filter({ hasText: '6 new' });
    await row.locator('.runrow').click();

    const link = page.locator('app-runs-page').getByRole('link', { name: /^All \d+$/ });
    await expect(link).toBeVisible();
    expect((await link.boundingBox())?.height).toBeGreaterThanOrEqual(40);
  });

  test('raw vacancies show their status without scrolling the table sideways', async ({ page }) => {
    await page.goto('/collect/raw');
    const table = page.locator('app-raw-page app-data-table');
    await expect(table.locator('tbody tr').first()).toBeVisible();

    const overflow = await table
      .locator('.dt-wrap')
      .evaluate((wrap) => wrap.scrollWidth - wrap.clientWidth);
    expect(overflow).toBe(0);
    await expect(table.locator('tbody tr').first().locator('app-pill')).toBeInViewport();
    expect(
      await table
        .locator('app-who .role')
        .evaluateAll((roles) => Math.min(...roles.map((role) => role.clientWidth))),
    ).toBeGreaterThanOrEqual(120);
  });

  test('a run opens under its row with its sources as lines of numbers', async ({
    page,
    request,
  }) => {
    expect((await request.post(`${SERVER}/e2e/runs`)).ok()).toBe(true);
    await page.goto('/collect/runs');

    const current = page.locator('app-run-list li.is-current');
    await expect(current.locator('.details h2')).toBeVisible();
    await expect(current.locator('.by-source-lines li')).toHaveCount(3);
    await expect(current.locator('.by-source-lines li').last()).toContainText('found 141');
    await expectAccessible(page, 'app-runs-page');
  });
});

test.describe('Collect without the sources', () => {
  test.use({ viewport: PHONE, colorScheme: 'dark' });

  test('each view says so once and Retry draws it', async ({ page }) => {
    for (const view of ['runs', 'raw', 'duplicates']) {
      await page.route('**/api/sources', (route) => route.fulfill({ status: 500, body: '' }));
      await page.goto(`/collect/${view}`);

      const problem = page.locator('app-load-problem');
      await expect(problem).toHaveCount(1);
      await expectAccessible(page, 'app-collect-page');

      await page.unroute('**/api/sources');
      await problem.getByRole('button', { name: 'Retry' }).click();
      await expect(problem).toHaveCount(0);
    }
  });
});
