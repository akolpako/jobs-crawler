import { type Page } from '@playwright/test';
import { dayMasks, expect, expectAccessible, SERVER, test } from './fixtures';

/** "Limits reset 9 Dec 2026, 00:50" carries the day the test runs: one box for every day and hour. */
const RESET_AT = { 'section[aria-label="jobs.ch"] .reset-at': 230 };

/** Settings → Sources on the example preset: jobs.ch has an adapter, LinkedIn and swissdevjobs have none. */
function card(page: Page, name: string) {
  return page.locator(`section[aria-label="${name}"]`);
}

test.afterEach(async ({ page }) => {
  await page.unrouteAll({ behavior: 'ignoreErrors' });
});

test.describe('Settings, sources', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/settings/sources');
    await expect(page.getByRole('heading', { name: 'Sources' })).toBeVisible();
  });

  test('switches a source on, changes its lists and saves it with its version', async ({
    page,
    request,
  }) => {
    const jobsch = card(page, 'jobs.ch');
    const toggle = jobsch.getByRole('switch', { name: 'Collect' });
    await expect(toggle).not.toBeChecked();

    await toggle.check();
    await jobsch.getByRole('button', { name: 'Add a location to jobs.ch' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('combobox').first().fill('Bern');
    await dialog.getByRole('option', { name: /^Bern/ }).first().click();
    await expect(dialog).toBeHidden();
    await expect(jobsch.getByRole('button', { name: 'Change location Bern' })).toBeVisible();
    await expect(jobsch.getByText('2 searches a run (2 keywords × 1 location)')).toBeVisible();

    await jobsch.getByRole('button', { name: 'Save' }).click();
    await expect(jobsch.getByText('Saved. The next collection reads jobs.ch.')).toBeVisible();
    await expect(toggle).toBeChecked();

    const stored = await request.get(`${SERVER}/api/sources`);
    const jobschStored = (await stored.json()).find((s: { id: string }) => s.id === 'jobsch');
    const places = await request.get(`${SERVER}/api/places`);
    const bern = (await places.json()).places.find(
      (entry: { place: { kind: string; name: string } }) =>
        entry.place.kind === 'city' && entry.place.name === 'Bern',
    );
    expect(jobschStored).toMatchObject({
      enabled: true,
      locations: [{ query: 'Bern', placeId: bern.place.id }],
    });
  });

  test('a source without an adapter is read only and cannot be switched on', async ({ page }) => {
    const careers = card(page, 'careers');
    await expect(careers.getByText('No adapter', { exact: true })).toBeVisible();
    await expect(careers.getByRole('switch', { name: 'Collect' })).toBeDisabled();
    await expect(careers.locator('button.line')).toHaveCount(0);
    await expect(careers.getByRole('button', { name: /^(Change|Remove) / })).toHaveCount(0);
    await expect(careers.getByText(/writes no runs/)).toBeVisible();
  });

  test('opens the limits from their one line and changes one there', async ({ page }) => {
    const jobsch = card(page, 'jobs.ch');
    const pages = jobsch.getByRole('button', { name: /^Pages per search/ });
    await expect(pages).toBeHidden();

    await jobsch.getByText('Limits', { exact: true }).click();
    await pages.click();
    await jobsch.getByRole('spinbutton', { name: 'Pages per search' }).fill('2');
    await jobsch.getByRole('button', { name: 'Done' }).click();

    await expect(jobsch.locator('summary .ch')).toHaveText('2 pages a search (changed)');
    await expect(pages).toBeVisible();
  });

  test('says there is nothing to reset and keeps the focus on the button', async ({ page }) => {
    const jobsch = card(page, 'jobs.ch');
    const reset = jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' });
    await reset.click();

    await expect(
      jobsch.getByText('Nothing to reset: jobs.ch sent no requests today and may run now.'),
    ).toBeVisible();
    await expect(page.getByRole('alertdialog')).toBeHidden();
    await expect(reset).toBeFocused();
  });

  test('resets the limits of jobs.ch after a question', async ({ page }) => {
    await jobschSentRequests(page);
    await page.reload();
    const jobsch = card(page, 'jobs.ch');
    await jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' }).click();
    const question = page.getByRole('alertdialog', { name: 'Reset the limits of jobs.ch?' });
    await expect(question).toContainText(/between runs\.(?! and)/);
    await expect(question).not.toContainText('cooldown');
    await expectAccessible(page, 'app-root');

    await question.getByRole('button', { name: 'Reset limits' }).click();

    await expect(
      jobsch.getByText(/^Limits reset\. jobs\.ch may send \d+ requests today/),
    ).toBeVisible();
    await expect(jobsch.locator('.today')).toContainText(/Requests today\s*0 \//);
    await expect(jobsch.getByText(/^Limits reset \d/)).toBeVisible();
    await expect(jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' })).toBeFocused();
  });

  test('passes the accessibility checks', async ({ page }) => {
    await expectAccessible(page, 'app-sources-page');
  });
});

test.describe('Settings, sources, limits disclosure', () => {
  test('opens and closes the limits from the keyboard', async ({ page }) => {
    await page.goto('/settings/sources');
    const limits = card(page, 'jobs.ch').locator('details.lim');
    const summary = limits.locator('summary');
    await expect(summary.locator('svg.chev')).toBeVisible();

    await summary.focus();
    await page.keyboard.press('Enter');
    await expect(limits).toHaveAttribute('open');
    await page.keyboard.press('Enter');
    await expect(limits).not.toHaveAttribute('open');
  });
});

for (const theme of ['light', 'dark'] as const) {
  test.describe(`Settings, sources, ${theme} theme`, () => {
    test.use({ colorScheme: theme });

    test('looks as agreed, the limits of jobs.ch open', async ({ page }) => {
      await page.goto('/settings/sources');
      const jobsch = card(page, 'jobs.ch');
      await jobsch.getByText('Limits', { exact: true }).click();
      await expect(jobsch.getByRole('button', { name: /^Requests a day/ })).toBeVisible();

      await expect(page).toHaveScreenshot(`sources-${theme}.png`);
      await expectAccessible(page, 'app-sources-page');
    });

    test('shows the reset button, the time of the reset and the question', async ({ page }) => {
      await jobschSentRequests(page);
      await page.goto('/settings/sources');
      const jobsch = card(page, 'jobs.ch');
      await jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' }).click();
      await page.getByRole('alertdialog').getByRole('button', { name: 'Reset limits' }).click();
      await expect(jobsch.getByText(/^Limits reset \d/)).toBeVisible();
      const mask = await dayMasks(page, RESET_AT);

      await expect(jobsch).toHaveScreenshot(`sources-reset-${theme}.png`, { mask });
      await jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' }).click();
      await expect(page.getByRole('alertdialog')).toBeVisible();
      await expect(page).toHaveScreenshot(`sources-reset-question-${theme}.png`, { mask });
    });

    test('keeps the reset icon button at the right of the line of the foot', async ({ page }) => {
      await page.goto('/settings/sources');
      const jobsch = card(page, 'jobs.ch');
      const reset = jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' });
      const nextRun = jobsch.getByText(/^Next run allowed/);
      await expect(reset).toBeVisible();
      const cardBox = (await jobsch.boundingBox())!;
      const buttonBox = (await reset.boundingBox())!;
      const nextRunBox = (await nextRun.boundingBox())!;

      expect(buttonBox.y).toBeLessThan(nextRunBox.y + nextRunBox.height);
      expect(buttonBox.y + buttonBox.height).toBeGreaterThan(nextRunBox.y);
      expect(cardBox.x + cardBox.width - (buttonBox.x + buttonBox.width)).toBeLessThan(20);
    });

    test('marks a changed limit readably', async ({ page }) => {
      await page.goto('/settings/sources');
      const jobsch = card(page, 'jobs.ch');
      await jobsch.getByText('Limits', { exact: true }).click();
      await jobsch.getByRole('button', { name: /^Pages per search/ }).click();
      await jobsch.getByRole('spinbutton', { name: 'Pages per search' }).fill('2');
      await jobsch.getByRole('button', { name: 'Done' }).click();
      await expect(jobsch.locator('summary .ch')).toBeVisible();

      await expectAccessible(page, 'app-sources-page');
    });
  });
}

test.describe('Settings, sources, 390px', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('wraps the foot of a card with its reset button inside the card', async ({ page }) => {
    await page.goto('/settings/sources');
    const jobsch = card(page, 'jobs.ch');
    const reset = jobsch.getByRole('button', { name: 'Reset limits of jobs.ch' });
    await expect(reset).toBeVisible();
    const cardBox = (await jobsch.boundingBox())!;
    const buttonBox = (await reset.boundingBox())!;
    expect(buttonBox.x + buttonBox.width).toBeLessThanOrEqual(cardBox.x + cardBox.width);
    expect(cardBox.x + cardBox.width - (buttonBox.x + buttonBox.width)).toBeLessThan(20);

    await expect(jobsch).toHaveScreenshot('sources-reset-phone.png');
  });
});

async function resetLimitsOfJobsch(page: Page): Promise<void> {
  await card(page, 'jobs.ch').getByRole('button', { name: 'Reset limits of jobs.ch' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: 'Reset limits' }).click();
  await page.mouse.move(0, 0);
  await expect(page.locator('.tip-bubble')).toBeHidden();
}

/** jobs.ch has sent requests today, so a reset has something to clear; the seed has none. */
async function jobschSentRequests(page: Page): Promise<void> {
  await page.route('**/api/sources', async (route) => {
    const response = await route.fetch();
    const sources: { id: string; requestsToday: number }[] = await response.json();
    await route.fulfill({
      response,
      json: sources.map((s) => (s.id === 'jobsch' ? { ...s, requestsToday: 12 } : s)),
    });
  });
}

async function answerResetWithConflict(page: Page): Promise<void> {
  await page.route('**/api/sources/jobsch/reset-limits', (route) =>
    route.fulfill({
      status: 409,
      contentType: 'application/problem+json',
      body: JSON.stringify({ status: 409, detail: 'A collection is running.' }),
    }),
  );
}

async function insetsOfNotice(page: Page, kind: 'ok' | 'error') {
  const jobsch = card(page, 'jobs.ch');
  const notice = jobsch.locator(`p.notice-${kind}`);
  await expect(notice).toBeVisible();
  const cardBox = (await jobsch.boundingBox())!;
  const noticeBox = (await notice.boundingBox())!;
  const keywordsBox = (await jobsch.locator('.list h4').first().boundingBox())!;
  const limitsBox = (await jobsch.locator('details.lim').boundingBox())!;
  const footBox = (await jobsch.locator('div.foot').boundingBox())!;
  return {
    above: Math.round(noticeBox.y - (limitsBox.y + limitsBox.height)),
    below: Math.round(footBox.y - (noticeBox.y + noticeBox.height)),
    content: Math.round(keywordsBox.x - cardBox.x),
    left: Math.round(noticeBox.x - cardBox.x),
    right: Math.round(cardBox.x + cardBox.width - (noticeBox.x + noticeBox.width)),
  };
}

function expectAtInsetOfContent(
  insets: Awaited<ReturnType<typeof insetsOfNotice>>,
  notice: string,
) {
  expect.soft(insets.left, `${notice}: left`).toBe(insets.content);
  expect.soft(insets.right, `${notice}: right`).toBe(insets.content);
  expect.soft(insets.above, `${notice}: above and below`).toBe(insets.below);
}

for (const width of [1280, 390]) {
  test.describe(`Settings, sources, notice at ${width}px`, () => {
    test.use({ viewport: { width, height: 900 } });

    test('keeps the saved and the error notice inside the card at the inset of its content', async ({
      page,
    }) => {
      await jobschSentRequests(page);
      await page.goto('/settings/sources');
      await resetLimitsOfJobsch(page);
      expectAtInsetOfContent(await insetsOfNotice(page, 'ok'), 'saved notice');

      await answerResetWithConflict(page);
      await resetLimitsOfJobsch(page);
      expectAtInsetOfContent(await insetsOfNotice(page, 'error'), 'error notice');
    });
  });
}

for (const theme of ['light', 'dark'] as const) {
  for (const width of [1280, 390]) {
    test.describe(`Settings, sources, notices, ${theme} theme, ${width}px`, () => {
      test.use({ colorScheme: theme, viewport: { width, height: 900 } });

      test('shows the saved and the error notice inside the card', async ({ page }) => {
        await jobschSentRequests(page);
        await page.goto('/settings/sources');
        const jobsch = card(page, 'jobs.ch');
        await resetLimitsOfJobsch(page);
        await expect(jobsch.locator('p.notice-ok')).toBeVisible();
        const masks = { mask: await dayMasks(page, RESET_AT) };
        await expect(jobsch).toHaveScreenshot(`sources-notice-ok-${theme}-${width}.png`, masks);
        await expectAccessible(page, 'app-sources-page');

        await answerResetWithConflict(page);
        await resetLimitsOfJobsch(page);
        await expect(jobsch.locator('p.notice-error')).toBeVisible();
        await expect(jobsch).toHaveScreenshot(`sources-notice-error-${theme}-${width}.png`, masks);
        await expectAccessible(page, 'app-sources-page');
      });
    });
  }
}
