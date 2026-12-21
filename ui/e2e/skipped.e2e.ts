import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, SERVER, test } from './fixtures';

/**
 * The vacancies the built-in evaluation skips: `E2eSkipped` stores a built-in run that gave up on two vacancies of the
 * filter batch, so the Digest names them and Evaluate → To evaluate marks them until Evaluate again.
 */
async function skipTwo(request: APIRequestContext): Promise<void> {
  expect((await request.post(`${SERVER}/e2e/skipped`)).ok()).toBe(true);
}

/** The same run with the journal of its calls: three attempts of one batch lost both vacancies. */
async function skipTwoWithJournal(request: APIRequestContext): Promise<void> {
  expect((await request.post(`${SERVER}/e2e/skipped-journal`)).ok()).toBe(true);
}

async function openSkippingRun(page: Page) {
  await page.goto('/evaluate?view=runs');
  await page.getByRole('button', { name: /^Built-in/ }).click();
  const pane = page.locator('app-sheet [pane]');
  await expect(pane).toContainText('Junior Java Developer');
  return pane;
}

function attempts(pane: Locator, role: string) {
  return pane.locator('.refused > li', { hasText: role }).locator('.attempts > li');
}

function attentionRow(page: Page) {
  return page.locator('app-attention li', { hasText: 'skipped by the built-in evaluation' });
}

function list(page: Page) {
  return page.getByRole('list', { name: 'Vacancies that wait for evaluation' });
}

function skippedRows(page: Page) {
  return list(page)
    .getByRole('listitem')
    .filter({ has: page.locator('app-pill', { hasText: 'Skipped' }) });
}

function notice(page: Page) {
  return page.locator('app-waiting-view [list] .notice');
}

test.describe('Skipped by the built-in evaluation', () => {
  test('leads from the Digest to the marked vacancies and evaluates them again', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.goto('/digest');

    const row = attentionRow(page);
    await expect(row).toContainText('2 vacancies were skipped by the built-in evaluation.');
    await row.getByRole('link', { name: 'Evaluate again' }).click();

    await expect(page).toHaveURL(/\/evaluate\?view=waiting$/);
    await expect(skippedRows(page)).toHaveCount(2);
    await expect(notice(page)).toContainText(
      '2 vacancies were skipped by the built-in evaluation.',
    );
    await skippedRows(page).filter({ hasText: 'Junior Java Developer' }).click();
    await expect(page.locator('app-sheet [pane]')).toContainText(
      'The model gave no verdict for the hard rule level after two corrections',
    );
    await expectAccessible(page, 'app-evaluate-page');

    await notice(page).getByRole('button', { name: 'Evaluate again' }).click();

    await expect(page.locator('app-waiting-view [list] [aria-live]')).toContainText(
      'The next built-in run takes them again.',
    );
    await expect(notice(page)).toHaveCount(0);
    await expect(skippedRows(page)).toHaveCount(0);
    await page.goto('/digest');
    await expect(page.locator('app-attention')).toBeVisible();
    await expect(attentionRow(page)).toHaveCount(0);
  });

  test('evaluates one skipped vacancy again and leaves the other marked', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.goto('/evaluate?view=waiting');
    await expect(skippedRows(page)).toHaveCount(2);
    await skippedRows(page).filter({ hasText: 'Junior Java Developer' }).click();

    await page.getByRole('button', { name: 'Evaluate this one again' }).click();

    await expect(page.locator('app-waiting-view [pane] [aria-live]')).toContainText(
      'The next built-in run takes it again.',
    );
    await expect(skippedRows(page)).toHaveCount(1);
    await expect(skippedRows(page)).not.toContainText('Junior Java Developer');
    await expect(notice(page)).toContainText('1 vacancy was skipped by the built-in evaluation.');
  });

  test('marks nothing and offers nothing to evaluate again when nothing is skipped', async ({
    page,
    request,
  }) => {
    expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
    await page.goto('/evaluate?view=waiting');

    await expect(list(page).getByRole('listitem').first()).toBeVisible();
    await expect(skippedRows(page)).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Evaluate again' })).toHaveCount(0);
  });

  test('shows the list without marks when the skipped vacancies cannot be read', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.route('**/api/evaluation/skipped', (route) =>
      route.fulfill({ status: 503, body: '' }),
    );
    await page.goto('/evaluate?view=waiting');

    await expect(list(page).getByRole('listitem').first()).toBeVisible();
    await expect(skippedRows(page)).toHaveCount(0);
  });

  test('says a run started meanwhile when the server refuses Evaluate again', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.route('**/api/evaluation/skipped/reset', (route) =>
      route.fulfill({
        status: 409,
        contentType: 'application/problem+json',
        json: {
          type: 'about:blank',
          title: 'Conflict',
          status: 409,
          detail: 'A built-in run goes.',
          instance: '/api/evaluation/skipped/reset',
        },
      }),
    );
    await page.goto('/evaluate?view=waiting');

    await notice(page).getByRole('button', { name: 'Evaluate again' }).click();

    await expect(page.getByRole('alert')).toHaveText(
      'A built-in run started meanwhile; evaluate them again once it has ended.',
    );
    await expect(skippedRows(page)).toHaveCount(2);
  });
});

test.describe('Calls that lost the skipped vacancies', () => {
  test('the run says under each vacancy at which attempt and why it was lost', async ({
    page,
    request,
  }) => {
    await skipTwoWithJournal(request);
    const pane = await openSkippingRun(page);

    await expect(attempts(pane, 'Junior Java Developer')).toHaveText([
      /^Attempt 1: returned 2 of 2, 2 with errors\s*this one: wrong shape: the quote is longer than 300 characters/,
      /^Attempt 2, correction: returned 1 of 2, 1 with errors\s*this one: not in the answer/,
      /^Attempt 3, correction: returned 0 of 2\s*this one: not in the answer$/,
    ]);
    await expect(attempts(pane, 'Senior Backend Engineer')).toHaveCount(3);
    await expect(pane.getByRole('heading', { name: 'Retries' })).toBeVisible();
    await expect(
      attempts(pane, 'Junior Java Developer').first().locator('app-wrong-places li'),
    ).toHaveText(/^musterlingen: Place musterlingen: no answer under its key/);
    await expect(pane.locator('.places-not-taken app-wrong-places li')).toHaveText([
      /^beispielstadt: /,
      /^testwil am see: /,
    ]);
    await expectAccessible(page, 'app-evaluate-page');

    await attempts(pane, 'Junior Java Developer').first().getByText('Answer of the model').click();
    await expect(attempts(pane, 'Junior Java Developer').first().locator('pre')).toContainText(
      '"verdicts": [',
    );
  });

  test('says an answer that is no longer kept is gone', async ({ page, request }) => {
    await skipTwoWithJournal(request);
    await page.route('**/api/runs/*/model-calls/*/answer', (route) =>
      route.fulfill({
        status: 404,
        contentType: 'application/problem+json',
        json: {
          type: 'about:blank',
          title: 'Not Found',
          status: 404,
          detail: 'The answer of this model call is no longer kept.',
          instance: '/api/runs/run/model-calls/call/answer',
        },
      }),
    );
    const pane = await openSkippingRun(page);

    await attempts(pane, 'Junior Java Developer').first().getByText('Answer of the model').click();

    await expect(attempts(pane, 'Junior Java Developer').first()).toContainText(
      'This answer is no longer kept: answers are kept for 30 days.',
    );
    await expect(pane.getByRole('alert')).toHaveCount(0);
  });

  test('a run without a journal opens as before', async ({ page, request }) => {
    await skipTwo(request);
    const pane = await openSkippingRun(page);

    await expect(pane).toContainText(
      'The model gave no verdict for the hard rule level after two corrections',
    );
    await expect(pane.locator('.attempts')).toHaveCount(0);
    await expect(pane.getByRole('heading', { name: 'Retries' })).toHaveCount(0);
  });
});

const LOOKS = {
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, use] of Object.entries(LOOKS)) {
  test.describe(`Skipped by the built-in evaluation, ${look}`, () => {
    test.use(use);

    test('the marked list looks as agreed and passes the accessibility checks', async ({
      page,
      request,
    }) => {
      await skipTwo(request);
      await page.goto('/evaluate?view=waiting');
      await expect(skippedRows(page)).toHaveCount(2);

      await expect(page.locator('app-waiting-view')).toHaveScreenshot(`skipped-${look}.png`, {
        mask: [list(page).locator('.when')],
      });
      await expectAccessible(page, 'app-evaluate-page');
    });

    test('Runs says how many are skipped and leads to them', async ({ page, request }) => {
      await skipTwo(request);
      await page.goto('/evaluate?view=runs');
      const row = page.locator('app-evaluation-runs-view [list] app-attention');

      await expect(row).toContainText('2 vacancies were skipped by the built-in evaluation.');
      await expect(row).toHaveScreenshot(`skipped-runs-${look}.png`);
      await expectAccessible(page, 'app-evaluate-page');
      await row.getByRole('link', { name: 'To evaluate' }).click();

      await expect(page).toHaveURL(/\/evaluate\?view=waiting$/);
      await expect(skippedRows(page)).toHaveCount(2);
    });

    test('the attempts under the skipped vacancies look as agreed', async ({ page, request }) => {
      await skipTwoWithJournal(request);
      const pane = await openSkippingRun(page);
      const refused = pane.locator('section', { has: page.locator('.refused') });
      await expect(attempts(pane, 'Senior Backend Engineer')).toHaveCount(3);

      await expect(refused).toHaveScreenshot(`skipped-attempts-${look}.png`);
      await expect(pane.locator('.places-not-taken')).toHaveScreenshot(
        `skipped-places-${look}.png`,
      );
      await expectAccessible(page, 'app-evaluate-page');
    });

    test('the pane of a skipped vacancy offers to evaluate that one again', async ({
      page,
      request,
    }) => {
      await skipTwo(request);
      await page.goto('/evaluate?view=waiting');
      await skippedRows(page).filter({ hasText: 'Junior Java Developer' }).click();
      const notice = page.locator('app-waiting-view section > .notice');

      await expect(notice.getByRole('button', { name: 'Evaluate this one again' })).toBeVisible();
      await expect(notice).toHaveScreenshot(`skipped-one-${look}.png`);
      await expectAccessible(page, 'app-evaluate-page');
    });
  });
}

test.describe('Skipped line of the Digest, dark theme at 390px', () => {
  test.use({ colorScheme: 'dark', viewport: { width: 390, height: 844 } });

  test('shows the skipped vacancies as one short row of Needs attention', async ({
    page,
    request,
  }) => {
    await skipTwo(request);
    await page.goto('/digest');

    const row = attentionRow(page);
    await expect(row.getByRole('link', { name: 'Evaluate again' })).toBeVisible();
    await expect(row).toHaveScreenshot('digest-skipped-row-dark-phone.png');
  });
});
