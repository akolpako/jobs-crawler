import { expect, test } from './fixtures';

const STARTED = '2026-11-22T08:00:00Z';
const FINISHED = '2026-11-22T08:05:00Z';

const LAUNCHES = {
  items: [
    {
      launchId: 'launch-1',
      trigger: 'manual',
      status: 'ok',
      dryRun: false,
      startedAt: STARTED,
      finishedAt: FINISHED,
      runs: [
        {
          id: 'run-1',
          stage: 'collect',
          source: 'jobsch',
          dryRun: false,
          launchId: 'launch-1',
          trigger: 'manual',
          status: 'ok',
          counters: {
            found: 1,
            new: 1,
            titleRejected: 0,
            saved: 1,
            fetched: 1,
            requests: 3,
            closed: 0,
            taken: 0,
            submitted: 0,
            rejected: null,
          },
          marks: [],
          errors: [],
          startedAt: STARTED,
          finishedAt: FINISHED,
        },
      ],
    },
  ],
  page: 0,
  size: 20,
  total: 1,
};

test('a link whose chunk the server no longer has loads the page anew', async ({ page }) => {
  await page.route('**/api/runs?*', (route) => route.fulfill({ json: LAUNCHES }));
  await page.route('**/api/vacancies?*launchId=launch-1*', async (route) =>
    route.fulfill({
      response: await route.fetch({ url: route.request().url().replace('launchId=launch-1', '') }),
    }),
  );
  await page.goto('/collect/runs');
  const link = page.getByRole('link', { name: 'All 1' });
  await expect(link).toBeVisible();
  await page.route('**/*.js', (route) => route.fulfill({ status: 404 }), { times: 1 });
  const reload = page.waitForEvent('load');

  await link.click();

  await reload;
  await expect(page).toHaveURL('/collect/raw?run=launch-1');
  await expect(page.getByRole('heading', { name: 'Raw vacancies' })).toBeVisible();
  await expect(page.getByText('One run only')).toBeVisible();
});
