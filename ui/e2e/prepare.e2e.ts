import { type Page } from '@playwright/test';
import { BUSY_KEY, KEY, saveKey, storePlan, uploadElsewhere } from './cv-testing';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectStructure,
  layoutShifts,
  LONG_ROLE,
  lowControls,
  ReviewScreen,
  scrollsSideways,
  shiftScore,
  stored,
  test,
} from './fixtures';

const READY_ROLE = 'Staff Software Engineer, Customer Data';
const CLOSED_ROLE = 'Senior Backend Engineer, Ticketing';

/** Prepare: To apply, with the old preparations of the agent, and those the employer closed while they waited here. */
function screen(page: Page) {
  const list = page.locator('app-prepare-page app-eval-list');
  return {
    title: page.locator('app-prepare-page .screen-head h2'),
    rows: list.locator('li.row'),
    current: list.locator('li.is-current'),
    pane: page.locator('app-prepare-pane'),
  };
}

/** Shortlists the best vacancy of Green in Review and goes to Prepare by the strip, as the user does. */
async function shortlistAndGoToPrepare(page: Page): Promise<string> {
  const review = new ReviewScreen(page);
  await review.open('green');
  const id = await review.idOf(LONG_ROLE);
  await review.press('s');
  await expect.poll(async () => (await stored(page.request, id)).status).toBe('shortlisted');
  await page.locator('app-pipeline li[data-stage="prepare"] a').first().click();
  await expect(page).toHaveURL(/\/prepare/);
  await screen(page).rows.filter({ hasText: LONG_ROLE }).locator('.head').click();
  await expect(screen(page).pane.locator('h3')).toHaveText(LONG_ROLE);
  return id;
}

/** Opens To apply on the vacancy the agent once prepared. */
async function openPrepared(page: Page): Promise<void> {
  await page.goto('/prepare?list=apply');
  await screen(page).rows.filter({ hasText: READY_ROLE }).locator('.head').click();
  await expect(screen(page).current).toContainText(READY_ROLE);
  await expect(screen(page).pane.locator('.actions')).toBeVisible();
}

function fit(page: Page) {
  return screen(page).pane.locator('app-cv-fit');
}

test.describe('Prepare', () => {
  test('opens To apply with an old preparation of the agent, its pill and no files', async ({
    page,
  }) => {
    const { title, rows, pane } = screen(page);
    await page.goto('/prepare');

    await expect(title).toHaveText('To apply');
    const ready = rows.filter({ hasText: READY_ROLE });
    await expect(ready.locator('app-pill')).toHaveText('Prepared');
    await expect(ready.locator('app-score .score')).toHaveAttribute(
      'aria-description',
      /^Shortlisted \d+ \w{3}\. \+2 Staff scope; \+3 Java, Spring, Kafka; \+1 Regulated domain = \d+, \d+\/100$/,
    );
    await expect(ready.locator('app-row-counts .cell')).toHaveText(['+3', '', '', '']);
    await expect(ready.locator('app-row-counts .sr-only')).toHaveText(
      '3 pluses, 0 minuses, 0 marks',
    );
    await openPrepared(page);
    await expect(pane.locator('.actions .btn')).toHaveText(['Mark applied', 'Reject x', 'Open o']);
    await expect(pane.locator('app-files')).toHaveCount(0);
    await expect(pane.locator('.why h4')).toContainText('Why Green');
    await expect(page.locator('app-screen-nav .rows .label')).toHaveCount(0);
    await expect(page.locator('app-stage-hint')).toContainText('Your turn');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('marks a shortlisted vacancy as applied straight away after the question', async ({
    page,
  }) => {
    const { current, pane } = screen(page);
    const id = await shortlistAndGoToPrepare(page);

    await pane.getByRole('button', { name: 'Mark applied' }).click();
    const question = page.getByRole('alertdialog', { name: 'Mark as applied?' });
    await expect(question).toContainText(
      `${LONG_ROLE} at Helvetic Payments AG moves to Applied, dated today. This cannot be taken back.`,
    );
    await question.getByRole('button', { name: 'Mark applied' }).click();

    await expect(current.locator('.outcome')).toHaveText('Applied today.');
    await expect(pane.locator('.state-note')).toContainText('Applied today.');
    await expect(pane.getByRole('link', { name: 'Show in Applied' })).toBeVisible();
    await expect.poll(async () => (await stored(page.request, id)).status).toBe('applied');
  });

  test('splits the pane into the CV tab and the Vacancy tab, kept in the address', async ({
    page,
    request,
  }) => {
    const { pane } = screen(page);
    await uploadElsewhere(request);
    await openPrepared(page);
    const tabs = pane.getByRole('tablist', { name: 'This vacancy' });

    await expect(tabs.getByRole('tab', { selected: true })).toHaveText('CV for this vacancy');
    await expect(pane.getByRole('tabpanel').locator('app-cv-fit')).toBeVisible();
    await expect(pane.locator('app-fact-grid, app-company-card, app-vacancy-text')).toHaveCount(0);
    await expectStructure(tabs, 'prepare-tabs.aria.yml');
    await expectAccessible(page, 'app-prepare-page');

    await tabs.getByRole('tab', { selected: true }).focus();
    await page.keyboard.press('ArrowRight');

    await expect(page).toHaveURL(/[?&]tab=vacancy/);
    await expect(tabs.getByRole('tab', { name: 'Vacancy', exact: true })).toBeFocused();
    await expect(fit(page)).toHaveCount(0);
    await expect(pane.getByRole('tabpanel').locator('app-vacancy-text')).toBeVisible();
    await expect(pane.locator('.actions .btn')).toHaveText(['Mark applied', 'Reject x', 'Open o']);
    await expectAccessible(page, 'app-prepare-page');

    await page.reload();
    await expect(tabs.getByRole('tab', { selected: true })).toHaveText('Vacancy');
  });

  test('puts one problem row with Add CV above the list while there is no CV', async ({ page }) => {
    await openPrepared(page);

    const problem = page.locator('app-prepare-page .cv-problem');
    await expect(problem).toContainText('No CV yet: vacancies are not compared with it.');
    await expect(page.locator('app-screen-nav button.want')).toHaveCount(0);
    await expect(screen(page).pane.getByRole('tablist')).toHaveCount(0);
    await expect(screen(page).pane.locator('app-vacancy-text')).toBeVisible();
    await problem.getByRole('link', { name: 'Add CV' }).click();

    await expect(page).toHaveURL(/\/prepare\?list=cv$/);
    await expect(page.locator('app-cv-panel .drop h3')).toHaveText('Add your CV');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('shows the words of the vacancy in the CV, its language and its headline', async ({
    page,
    request,
  }) => {
    await uploadElsewhere(request);
    await openPrepared(page);

    await expect(fit(page).locator('.fit-words dt')).toHaveText(['In your CV', 'Not in your CV']);
    await expect(fit(page).locator('.chip.found')).toHaveText(['PostgreSQL']);
    await expect(fit(page).locator('.chip.gap')).toHaveText(['AWS']);
    await expect(fit(page).locator('app-cv-checks')).toContainText('1 check passed');
    await expect(fit(page).locator('app-cv-checks .lines app-cv-line .words')).toContainText([
      'The top of your CV does not name the role',
    ]);
    await expect(fit(page)).not.toContainText(/\d+ ?%|\d+ of \d+/);
    await expect(fit(page).locator('app-cv-advice')).toContainText(
      'Recommendations need a key of Anthropic.',
    );
    await expect(fit(page).getByRole('link', { name: 'Add key' })).toBeVisible();
    await expectStructure(fit(page), 'prepare-cv-fit.aria.yml');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('says the provider failed and offers Try again', async ({ page, request }) => {
    await uploadElsewhere(request);
    await saveKey(request, BUSY_KEY);
    await openPrepared(page);

    const advice = fit(page).locator('app-cv-advice');
    await advice.getByRole('button', { name: 'Get recommendations' }).click();

    await expect(advice).toContainText(
      'Recommendations stopped: Anthropic limits the requests of this key.',
      { timeout: 15_000 },
    );
    await expect(advice.getByRole('button', { name: 'Try again' })).toBeEnabled();
  });

  test('offers the advice on a vacancy while CV review is off', async ({ page, request }) => {
    await uploadElsewhere(request);
    await saveKey(request, KEY);
    await storePlan(request, { off: 'cv_review' });
    await openPrepared(page);

    const advice = fit(page).locator('app-cv-advice');
    await advice.getByRole('button', { name: 'Get recommendations' }).click();
    await expect(advice.locator('.foot .checked')).toBeVisible({ timeout: 15_000 });

    await page.goto('/prepare?list=cv');
    const review = page.locator('app-cv-panel app-cv-advice');
    await expect(review).toContainText('“CV review” is off: your CV is not sent for it.');
    await expect(review.getByRole('link', { name: 'Turn on' })).toBeVisible();
    await expect(review.getByRole('button', { name: 'Get recommendations' })).toHaveCount(0);
    await expectAccessible(page, 'app-prepare-page');
  });

  test('left to /jobs asks no model and keeps the advice given before readable', async ({
    page,
    request,
  }) => {
    await uploadElsewhere(request);
    await saveKey(request, KEY);
    await openPrepared(page);
    const advice = fit(page).locator('app-cv-advice');
    await advice.getByRole('button', { name: 'Get recommendations' }).click();
    await expect(advice.locator('.foot .checked')).toBeVisible({ timeout: 15_000 });

    await storePlan(request, { prepare: 'agent' });
    await openPrepared(page);

    await expect(advice.locator('.foot .checked')).toBeVisible();
    await expect(advice).toContainText('run /jobs prepare in Claude Code');
    await expect(advice.getByRole('button')).toHaveCount(0);
    await expectAccessible(page, 'app-prepare-page');

    await page.goto('/prepare?list=cv');
    const review = page.locator('app-cv-panel app-cv-advice');
    await expect(review).toContainText('run /jobs prepare in Claude Code');
    await expect(review.getByRole('button')).toHaveCount(0);
  });

  test('rejects a shortlisted vacancy with a reason and opens it from the keyboard', async ({
    page,
  }) => {
    const { current, pane } = screen(page);
    const id = await shortlistAndGoToPrepare(page);

    await page.keyboard.press('x');
    await expect(page.getByRole('group', { name: /Why not\?/ })).toBeVisible();
    await page.keyboard.press('1');

    await expect(current.locator('.outcome')).toHaveText(/^Rejected: .+\.$/);
    await expect.poll(async () => (await stored(page.request, id)).status).toBe('rejected');
    await expect(pane.getByRole('link', { name: 'Show in Rejected' })).toBeVisible();
    await expect(pane.locator('.actions .btn')).toHaveText(['Show in Rejected', 'Open o']);

    await current.focus();
    await expect(current).toBeFocused();
    await page.keyboard.press('o');
    await expect(page).toHaveURL(/\/vacancy\//);
    await expect(page.locator('a.back')).toContainText('Prepare');
  });

  test('lists the vacancy the employer closed while it waited here', async ({ page }) => {
    const { title, rows, pane } = screen(page);
    await page.goto('/prepare');

    await page
      .locator('app-screen-nav .rows button', { hasText: 'Closed by the employer' })
      .click();

    await expect(title).toHaveText('Closed by the employer last 30 days');
    await expect(rows.locator('.role')).toHaveText([CLOSED_ROLE]);
    await expect(rows.locator('.when')).toHaveText(/^\s*· closed \d+ \w{3}$/);
    await expect(pane.locator('.actions .btn')).toHaveText(['Open o']);
    await expect(pane.locator('app-cv-fit')).toHaveCount(0);
    await expect(pane.getByRole('tablist')).toHaveCount(0);
    await expect(pane.locator('app-vacancy-text')).toBeVisible();
    await expectAccessible(page, 'app-prepare-page');
  });
});

test.describe('Prepare CV for a vacancy at narrow widths', () => {
  // At 1440px and 390px the tests of the look check it.
  test('stays inside the pane at 1024px', async ({ page, request }) => {
    await page.setViewportSize({ width: 1024, height: 900 });
    await uploadElsewhere(request);
    await saveKey(request, KEY);
    await openPrepared(page);
    await fit(page).getByRole('button', { name: 'Get recommendations' }).click();

    await expect(fit(page).locator('.recs li')).toHaveCount(1, { timeout: 15_000 });
    expect(await scrollsSideways(screen(page).pane)).toBe(false);
  });
});

test.describe('Prepare key hints', () => {
  for (const { width, shown } of [
    { width: 1179, shown: false },
    { width: 1180, shown: true },
  ]) {
    test(`${shown ? 'are offered' : 'are hidden'} at ${width}px with a pointer`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 800 });
      await page.goto('/prepare?list=apply');

      await expect(screen(page).title).toHaveText('To apply');
      await expect(page.getByRole('button', { name: 'Keys', exact: true })).toBeVisible({
        visible: shown,
      });
    });
  }
});

test.describe('Prepare on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('picks the list from the tiles and opens the pane under its row', async ({
    page,
    request,
  }) => {
    const { title, current } = screen(page);
    await uploadElsewhere(request);
    await page.goto('/prepare');
    const nav = page.locator('app-screen-nav .menu-mode');

    await expect(nav.locator('.tile').first()).toHaveText('Your CV');
    await expect(current).toContainText(READY_ROLE);
    await expect(current.locator('.details app-prepare-pane')).toBeVisible();
    await expect(page.locator('app-prepare-pane .pane-head')).toHaveCount(0);
    expect(await scrollsSideways(screen(page).pane)).toBe(false);
    expect(await lowControls(page.locator('app-prepare-page'))).toEqual([]);

    await nav.getByRole('button', { name: 'Other' }).click();
    await page.getByRole('menuitemradio', { name: /^Closed by the employer/ }).click();
    await expect(title).toHaveText('Closed by the employer last 30 days');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('moves nothing once its reads answer: two rows to apply with a CV', async ({
    page,
    request,
  }) => {
    await uploadElsewhere(request);
    const review = new ReviewScreen(page);
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);
    await review.press('s');
    await expect.poll(async () => (await stored(request, id)).status).toBe('shortlisted');

    await page.goto('/prepare?list=apply');
    await expect(screen(page).rows).toHaveCount(2);
    await expect(fit(page).locator('app-cv-checks')).toBeVisible();

    const shifts = await layoutShifts(page);
    expect(shiftScore(shifts), shifts.join('\n')).toBeLessThan(0.005);
  });

  for (const list of ['apply', 'closed', 'cv']) {
    test(`moves nothing once its reads answer: ${list}`, async ({ page, request }) => {
      await uploadElsewhere(request);
      await page.goto(`/prepare?list=${list}`);
      await expect(page.locator('app-eval-list li, app-cv-panel .file').first()).toBeVisible();

      const shifts = await layoutShifts(page);
      expect(shiftScore(shifts), shifts.join('\n')).toBeLessThan(0.005);
    });
  }
});

for (const look of [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
] as const) {
  test.describe(`Prepare CV for a vacancy, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('shows the tabs under the head and the vacancy on its tab', async ({ page, request }) => {
      await uploadElsewhere(request);
      await openPrepared(page);
      await screen(page).pane.getByRole('tab', { name: 'Vacancy', exact: true }).click();
      await expect(screen(page).pane.locator('app-vacancy-text')).toBeVisible();

      await expect(screen(page).pane.getByRole('tablist')).toHaveScreenshot(
        `prepare-tabs-${look.name}.png`,
      );
      await expectAccessible(page, 'app-prepare-page');
    });

    test('looks as agreed without a CV and with its recommendations', async ({ page, request }) => {
      await openPrepared(page);
      await expect(page.locator('app-prepare-page .cv-problem')).toHaveScreenshot(
        `prepare-cv-fit-none-${look.name}.png`,
      );

      await uploadElsewhere(request);
      await saveKey(request, KEY);
      await page.reload();
      await fit(page).getByRole('button', { name: 'Get recommendations' }).click();
      await expect(fit(page).locator('.recs li')).toHaveCount(1, { timeout: 15_000 });

      expect(await scrollsSideways(screen(page).pane)).toBe(false);
      await expect(fit(page)).toHaveScreenshot(`prepare-cv-fit-${look.name}.png`, {
        mask: await dayMasks(page, { 'app-prepare-pane app-cv-advice .foot .checked': 100 }),
      });
      await expectAccessible(page, 'app-prepare-page');
    });
  });
}
