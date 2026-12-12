import { type Page } from '@playwright/test';
import { BUSY_KEY, KEY, saveKey, uploadElsewhere } from './cv-testing';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectStructure,
  LONG_ROLE,
  ReviewScreen,
  stored,
  test,
} from './fixtures';

const READY_ROLE = 'Staff Software Engineer, Customer Data';
const CLOSED_ROLE = 'Senior Backend Engineer, Ticketing';

/** Prepare: To apply, with the old preparations of the agent, and those the employer closed while they waited here. */
function screen(page: Page) {
  const list = page.locator('app-pick-list');
  return {
    title: page.locator('app-prepare-page .screen-head h2'),
    rows: list.locator('li'),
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
  await screen(page).rows.filter({ hasText: LONG_ROLE }).locator('.pick').click();
  await expect(screen(page).pane.locator('h3')).toHaveText(LONG_ROLE);
  return id;
}

/** Opens To apply on the vacancy the agent once prepared. */
async function openPrepared(page: Page): Promise<void> {
  await page.goto('/prepare?list=apply');
  await screen(page).rows.filter({ hasText: READY_ROLE }).locator('.pick').click();
  await expect(screen(page).pane.locator('h3')).toHaveText(READY_ROLE);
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
      /^\+2 Staff scope, \+3 Java, Spring, Kafka, \+1 Regulated domain = \d+, \d+\/100$/,
    );
    await openPrepared(page);
    await expect(pane.locator('.actions button')).toHaveText([
      'Mark applied',
      'Reject x',
      'Open o',
    ]);
    await expect(pane.locator('.next')).toContainText(
      'the agent had it prepared. Send the application yourself, then mark it as applied.',
    );
    await expect(pane.locator('app-files')).toHaveCount(0);
    await pane.getByRole('tab', { name: 'Vacancy' }).click();
    await expect(pane.locator('app-rating-why h4')).toContainText('Why Green');
    await expect(page.locator('app-stage-hint')).toContainText(
      'Add your CV here and get its checks. /jobs prepare in Claude Code does the same.',
    );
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
      `${LONG_ROLE} at Helvetic Payments AG moves to Applied with today as the day it was sent. This cannot be taken back.`,
    );
    await question.getByRole('button', { name: 'Mark applied' }).click();

    await expect(current.locator('.outcome')).toHaveText('Applied today.');
    await expect(pane.locator('.state-note')).toContainText(
      'Applied today. Applied shows the application.',
    );
    await expect.poll(async () => (await stored(page.request, id)).status).toBe('applied');
  });

  test('splits the pane into the CV tab and the Vacancy tab, kept in the address', async ({
    page,
  }) => {
    const { pane } = screen(page);
    await openPrepared(page);
    const tabs = pane.getByRole('tablist', { name: 'This vacancy' });

    await expect(tabs.getByRole('tab', { selected: true })).toHaveText('CV & recommendations');
    await expect(pane.getByRole('tabpanel').locator('app-cv-fit')).toBeVisible();
    await expect(pane.locator('app-fact-grid, app-company-card, app-vacancy-text')).toHaveCount(0);
    await expectStructure(tabs, 'prepare-tabs.aria.yml');
    await expectAccessible(page, 'app-prepare-page');

    await tabs.getByRole('tab', { selected: true }).focus();
    await page.keyboard.press('ArrowRight');

    await expect(page).toHaveURL(/[?&]tab=vacancy/);
    await expect(tabs.getByRole('tab', { name: 'Vacancy' })).toBeFocused();
    await expect(fit(page)).toHaveCount(0);
    await expect(pane.getByRole('tabpanel').locator('app-company-card')).toBeVisible();
    await expect(pane.getByRole('tabpanel').locator('app-vacancy-text')).toBeVisible();
    await expect(pane.locator('.actions button')).toHaveText([
      'Mark applied',
      'Reject x',
      'Open o',
    ]);
    await expectAccessible(page, 'app-prepare-page');

    await page.reload();
    await expect(tabs.getByRole('tab', { selected: true })).toHaveText('Vacancy');
  });

  test('offers Add CV on a vacancy while there is no CV', async ({ page }) => {
    await openPrepared(page);

    await expect(fit(page).locator('p.lead')).toHaveText(
      'Add your CV to see which words of this vacancy it has and what to stress.',
    );
    const add = fit(page).getByRole('link', { name: 'Add CV' });
    await expect(add).toHaveClass(/primary/);
    await expect(page.locator('app-screen-nav .rows button.want')).toHaveText('Add CV');
    await add.click();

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

    await expect(fit(page).locator('h4').first()).toContainText('technical words of the vacancy');
    await expect(fit(page).locator('.chip.found')).toHaveText(['PostgreSQL']);
    await expect(fit(page).locator('.chip.gap')).toHaveText(['AWS']);
    await expect(fit(page).locator('.lines app-cv-line .words')).toHaveText([
      'Both in English.',
      'The top of your CV does not name the role “Staff Software Engineer, Customer Data”.',
    ]);
    await expect(fit(page)).not.toContainText(/\d+ ?%|\d+ of \d+/);
    await expect(fit(page).locator('app-cv-advice')).toContainText(
      'Recommendations need an API key in Settings → AI.',
    );
    await expectStructure(fit(page), 'prepare-cv-fit.aria.yml');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('gets the recommendations for the vacancy by the button', async ({ page, request }) => {
    await uploadElsewhere(request);
    await saveKey(request, KEY);
    await openPrepared(page);

    const advice = fit(page).locator('app-cv-advice');
    await advice.getByRole('button', { name: 'Get recommendations' }).click();

    await expect(advice.locator('.recs li')).toContainText('(e2e)', { timeout: 15_000 });
    await expect(advice.locator('.recs q')).toContainText(READY_ROLE);
    await expect(advice.getByRole('button', { name: 'Check again' })).toBeEnabled();
  });

  test('says Claude reads the CV while the call for the vacancy runs', async ({
    page,
    request,
  }) => {
    await uploadElsewhere(request);
    await page.route('**/api/vacancies/*/cv-fit', async (route) => {
      if (route.request().method() !== 'GET') return route.continue();
      const body = await (await route.fetch()).json();
      body.fit = { ...body.fit, state: 'running' };
      body.advice = { canRun: true, blockedBy: null, estimateUsd: 0.05 };
      return route.fulfill({ json: body });
    });

    await openPrepared(page);

    const advice = fit(page).locator('app-cv-advice');
    await expect(advice).toContainText('Claude is reading your CV…');
    await expect(advice.getByRole('button', { name: 'Get recommendations' })).toBeDisabled();
  });

  test('says the provider failed and offers Try again', async ({ page, request }) => {
    await uploadElsewhere(request);
    await saveKey(request, BUSY_KEY);
    await openPrepared(page);

    const advice = fit(page).locator('app-cv-advice');
    await advice.getByRole('button', { name: 'Get recommendations' }).click();

    await expect(advice).toContainText('Anthropic limits the requests of this key now.', {
      timeout: 15_000,
    });
    await expect(advice.getByRole('button', { name: 'Try again' })).toBeEnabled();
  });

  test('rejects a shortlisted vacancy with a reason and opens it from the keyboard', async ({
    page,
  }) => {
    const { current, pane } = screen(page);
    const id = await shortlistAndGoToPrepare(page);

    await page.keyboard.press('x');
    await expect(page.getByRole('group', { name: /Why not\?/ })).toBeVisible();
    await page.keyboard.press('1');

    await expect(current.locator('.outcome')).toHaveText(/^Rejected: /);
    await expect.poll(async () => (await stored(page.request, id)).status).toBe('rejected');
    await expect(pane.locator('.actions button')).toHaveText(['Open o']);

    await current.locator('.pick').focus();
    await expect(current).toHaveCSS('outline-style', 'solid');
    await expect(current.locator('.pick')).toHaveCSS('outline-style', 'none');

    await page.keyboard.press('o');
    await expect(page).toHaveURL(/\/vacancy\//);
    await expect(page.locator('a.back')).toContainText('Prepare');
  });

  test('lists under Other the vacancy the employer closed while it waited here', async ({
    page,
  }) => {
    const { title, rows, pane } = screen(page);
    await page.goto('/prepare');

    await page
      .locator('app-screen-nav .rows button', { hasText: 'Closed by the employer' })
      .click();

    await expect(title).toHaveText('Closed by the employer');
    await expect(rows.locator('.role')).toHaveText([CLOSED_ROLE]);
    await expect(rows.locator('.date')).toHaveText(/^closed \d+ \w{3}$/);
    await expect(rows.locator('.date')).toHaveAttribute('aria-description', 'Posted 10 Nov');
    await expect(pane.locator('.actions button')).toHaveText(['Open o']);
    await expect(pane.locator('.state-note')).toContainText(
      'It was in work; there is nothing to send.',
    );
    await expect(pane.locator('app-cv-fit')).toHaveCount(0);
    await expect(pane.getByRole('tablist')).toHaveCount(0);
    await expect(pane.locator('app-vacancy-text')).toBeVisible();
    await expectAccessible(page, 'app-prepare-page');
  });
});

/** Whether the pane or anything around it scrolls sideways. */
async function scrollsSideways(page: Page): Promise<boolean> {
  return screen(page).pane.evaluate((pane) => {
    for (let at: Element | null = pane; at; at = at.parentElement) {
      if (at.scrollWidth > at.clientWidth) {
        return true;
      }
    }
    return false;
  });
}

test.describe('Prepare CV for a vacancy at narrow widths', () => {
  for (const width of [1440, 1024, 390]) {
    test(`stays inside the pane at ${width}px`, async ({ page, request }) => {
      await page.setViewportSize({ width, height: 900 });
      await uploadElsewhere(request);
      await saveKey(request, KEY);
      await openPrepared(page);
      await fit(page).getByRole('button', { name: 'Get recommendations' }).click();

      await expect(fit(page).locator('.recs li')).toHaveCount(1, { timeout: 15_000 });
      expect(await scrollsSideways(page)).toBe(false);
    });
  }
});

test.describe('Prepare key hints', () => {
  for (const { width, shown } of [
    { width: 1000, shown: false },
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

  test('picks the list from one row of segments and stacks the pane under the list', async ({
    page,
  }) => {
    const { title, current, pane } = screen(page);
    await page.goto('/prepare');
    const segments = page.locator('app-screen-nav .levels .segments');

    await expect(segments.locator('button')).toHaveText(['Add CV', 'To apply 1', 'Closed 1']);
    await expect(segments.locator('button.want')).toHaveText('Add CV');
    await expect(current).toContainText(READY_ROLE);
    await expect(pane.locator('h3')).toBeVisible();

    await segments.getByRole('button', { name: /^Closed/ }).click();
    await expect(title).toHaveText('Closed by the employer');
    await expectAccessible(page, 'app-prepare-page');
  });
});

for (const look of [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
  { name: 'phone-dark', colorScheme: 'dark', viewport: { width: 390, height: 844 } },
] as const) {
  test.describe(`Prepare CV for a vacancy, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('shows the tabs under the head and the vacancy on its tab', async ({ page }) => {
      await openPrepared(page);
      await screen(page).pane.getByRole('tab', { name: 'Vacancy' }).click();
      await expect(screen(page).pane.locator('app-vacancy-text')).toBeVisible();

      await expect(screen(page).pane.getByRole('tablist')).toHaveScreenshot(
        `prepare-tabs-${look.name}.png`,
      );
      await expectAccessible(page, 'app-prepare-page');
    });

    test('looks as agreed without a CV and with its recommendations', async ({ page, request }) => {
      await openPrepared(page);
      await expect(fit(page)).toHaveScreenshot(`prepare-cv-fit-none-${look.name}.png`);

      await uploadElsewhere(request);
      await saveKey(request, KEY);
      await page.reload();
      await fit(page).getByRole('button', { name: 'Get recommendations' }).click();
      await expect(fit(page).locator('.recs li')).toHaveCount(1, { timeout: 15_000 });

      await expect(fit(page)).toHaveScreenshot(`prepare-cv-fit-${look.name}.png`, {
        mask: await dayMasks(page, { 'app-prepare-pane app-cv-advice .foot span': 170 }),
      });
      await expectAccessible(page, 'app-prepare-page');
    });
  });
}
