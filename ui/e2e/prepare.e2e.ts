import { type APIRequestContext, type Page } from '@playwright/test';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectStructure,
  LONG_ROLE,
  ReviewScreen,
  SERVER,
  stored,
  test,
} from './fixtures';

const READY_ROLE = 'Staff Software Engineer, Customer Data';
const CLOSED_ROLE = 'Senior Backend Engineer, Ticketing';
const APPLICATIONS = '/Users/me/Documents/applications/Aare Data/';

/** Prepare: the vacancies shortlisted, in work and ready, and those the employer closed while they were prepared. */
function screen(page: Page) {
  const list = page.locator('app-pick-list');
  return {
    title: page.locator('app-prepare-page .screen-head h2'),
    rows: list.locator('li'),
    current: list.locator('li.is-current'),
    pane: page.locator('app-prepare-pane'),
  };
}

/** Shortlists the best vacancy of Green in Review and goes to Not started by the strip, as the user does. */
async function shortlistAndGoToPrepare(page: Page): Promise<string> {
  const review = new ReviewScreen(page);
  await review.open('green');
  const id = await review.idOf(LONG_ROLE);
  await review.press('s');
  await expect.poll(async () => (await stored(page.request, id)).status).toBe('shortlisted');
  await page.locator('app-pipeline li[data-stage="prepare"] a').first().click();
  await expect(page).toHaveURL(/\/prepare/);
  await page.locator('app-screen-nav .rows button', { hasText: 'Not started' }).click();
  return id;
}

/** What the agent does through `vacancy_set_preparation`: the call over MCP, as the skill makes it. */
async function setPreparation(
  request: APIRequestContext,
  args: Record<string, unknown>,
): Promise<void> {
  const response = await request.post(`${SERVER}/mcp`, {
    headers: { Accept: 'application/json, text/event-stream' },
    data: {
      jsonrpc: '2.0',
      id: 1,
      method: 'tools/call',
      params: { name: 'vacancy_set_preparation', arguments: args },
    },
  });
  expect(response.ok()).toBe(true);
  const answer = await response.json();
  expect(answer.result.isError ?? false, answer.result.content?.[0]?.text).toBe(false);
}

const WORDS_ONLY_CHECK = { method: 'keywords', gaps: ['Kotlin', 'Azure'] };

/** A check whose notes and gap hold words longer than the pane is wide at 390px. */
const LONG_WORDS_CHECK = {
  method: 'resume_matcher',
  extractability: 'partial',
  parseIssues: [
    'The email andrea.muster.softwareengineering@examplemail.example.com is split.',
    `The link ${'https://example.com/andrea-muster/'.padEnd(105, 'x')}.`,
  ],
  gaps: ['Kubernetes-Operator-Lifecycle-Management'],
};

/**
 * The user shortlists a vacancy and the agent starts it with a CV checked as given (by the words only unless told);
 * opens In work.
 */
async function startInWorkWithCheck(
  page: Page,
  check: Record<string, unknown> = WORDS_ONLY_CHECK,
): Promise<void> {
  const found = await (
    await page.request.get(`${SERVER}/api/vacancies?q=${encodeURIComponent('Payments Settlement')}`)
  ).json();
  const id: string = found.items.find((item: { role: string }) => item.role === LONG_ROLE).id;
  const shortlisted = await page.request.patch(`${SERVER}/api/vacancies/${id}/status`, {
    data: { status: 'shortlisted' },
  });
  expect(shortlisted.ok()).toBe(true);
  const cv = '/Users/me/Documents/applications/Settlement/CV_Andrea_Muster.pdf';
  await setPreparation(page.request, {
    id,
    status: 'preparing',
    notePath: '/Users/me/Documents/applications/Settlement/Settlement.md',
    files: [{ kind: 'cv', path: cv }],
    cvCheck: { ...check, file: cv },
  });
  await page.goto('/prepare?list=work');
  await expect(screen(page).pane.locator('h3')).toHaveText(LONG_ROLE);
}

test.describe('Prepare', () => {
  test('opens Ready to apply with the application the agent finished, its note and its files', async ({
    page,
  }) => {
    const { title, current, pane } = screen(page);
    await page.goto('/prepare');

    await expect(title).toHaveText('Ready to apply');
    await expect(current.locator('.role')).toHaveText(READY_ROLE);
    await expect(current.locator('app-score .score')).toHaveAttribute(
      'title',
      /^\+\d .* = \d+, \d+\/100$/,
    );
    await expect(pane.locator('.actions button')).toHaveText([
      'Mark applied',
      'Reject x',
      'Open o',
    ]);
    await expect(pane.locator('.next')).toHaveText(
      'Ready since 21 Nov. Send the files yourself, then mark it as applied.',
    );
    await expect(pane.locator('app-files .path')).toHaveText([
      `${APPLICATIONS}Aare Data.md`,
      `${APPLICATIONS}CV_Andrea_Muster.pdf`,
      `${APPLICATIONS}Motivationsschreiben_Andrea_Muster.pdf`,
      `${APPLICATIONS}cv-variant.yaml`,
    ]);
    await expect(pane.locator('app-rating-why h4')).toContainText('Why Green');
    await expect(page.locator('app-stage-hint')).toContainText('Run /jobs prepare in Claude Code.');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('shows the check of the CV under the files of Ready to apply', async ({ page }) => {
    const { pane } = screen(page);
    await page.goto('/prepare?list=ready');
    const check = pane.locator('app-cv-check');

    await expect(check.locator('h4')).toHaveText(/^\s*CV check\s+Resume-Matcher · 21 Nov\s*$/);
    await expect(check.locator('.cv-line > div')).toContainText(
      'Reads in full. A parser gets all the text of CV_Andrea_Muster.pdf. Worth a look:',
    );
    await expect(check.locator('.cv-issues li')).toHaveText(['The photo is skipped.']);
    await expect(check.locator('.chip')).toHaveText(['Kafka Streams', 'Terraform', 'On-call']);
    await expect(check).not.toContainText(/\d+ ?%|\d+ of \d+/);
    await expectAccessible(page, 'app-prepare-page');
  });

  test('shows the check the agent recorded on a vacancy in work', async ({ page }) => {
    await startInWorkWithCheck(page);
    const check = screen(page).pane.locator('app-cv-check');

    await expect(check.locator('h4 small')).toHaveText(/^words only · \d+ \w{3}$/);
    await expect(check.locator('.cv-line > div')).toHaveText(
      'Not parsed. Resume-Matcher is off, so the agent compared the words of the vacancy with the text of ' +
        'CV_Andrea_Muster.pdf only.',
    );
    await expect(check.locator('.chip')).toHaveText(['Kotlin', 'Azure']);
    await expectStructure(check, 'prepare-cv-check-work.aria.yml');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('marks the ready application as applied after the question', async ({ page }) => {
    const { current, pane } = screen(page);
    await page.goto('/prepare?list=ready');

    await pane.getByRole('button', { name: 'Mark applied' }).click();
    const question = page.getByRole('alertdialog', { name: 'Mark as applied?' });
    await expect(question).toContainText(
      `${READY_ROLE} at Aare Data AG moves to Applied with today as the day it was sent and its four files.`,
    );
    await question.getByRole('button', { name: 'Mark applied' }).click();

    await expect(current.locator('.outcome')).toHaveText('Applied today.');
    await expect(pane.locator('.state-note')).toContainText('Applied today.');
    const applied = await (await page.request.get(`${SERVER}/api/vacancies?status=applied`)).json();
    expect(applied.items.map((item: { role: string }) => item.role)).toEqual([READY_ROLE]);
  });

  test('rejects a shortlisted vacancy with a reason and opens another from the keyboard', async ({
    page,
  }) => {
    const { title, current, pane } = screen(page);
    const id = await shortlistAndGoToPrepare(page);

    await expect(title).toHaveText('Not started');
    await expect(current.locator('.role')).toHaveText(LONG_ROLE);
    await expect(pane.locator('h3')).toHaveText(LONG_ROLE);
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

  test('lists under Other the vacancy the employer closed while it was in work', async ({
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
    await expect(rows.locator('.date')).toHaveAttribute('title', 'Posted 10 Nov');
    await expect(pane.locator('.actions button')).toHaveText(['Open o']);
    await expect(pane.locator('.state-note')).toContainText(
      'It was in work; there is nothing to send.',
    );
    await expectAccessible(page, 'app-prepare-page');
  });

  test('an empty list leads to the list with rows', async ({ page }) => {
    const { title } = screen(page);
    await page.goto('/prepare?list=work');

    await expect(title).toHaveText('In work');
    await page.getByRole('button', { name: 'Go to Ready to apply (1)' }).click();

    await expect(title).toHaveText('Ready to apply');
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

test.describe('Prepare CV check with long words', () => {
  for (const width of [1440, 1024, 390]) {
    test(`breaks them inside the pane at ${width}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 });
      await startInWorkWithCheck(page, LONG_WORDS_CHECK);
      const check = screen(page).pane.locator('app-cv-check');

      await expect(check.locator('.cv-issues li')).toHaveCount(2);
      await expect(check.locator('.chip')).toHaveText(['Kubernetes-Operator-Lifecycle-Management']);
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
    test(`${shown ? 'are shown' : 'are hidden'} at ${width}px with a pointer`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      await page.goto('/prepare?list=work');

      await expect(screen(page).title).toHaveText('In work');
      await expect(page.locator('app-key-hints .keys')).toBeVisible({ visible: shown });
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

    await expect(segments.locator('button')).toHaveText([
      'Add CV',
      'Ready 1',
      'In work 0',
      'Not started 0',
      'Closed 1',
    ]);
    await expect(current).toContainText(READY_ROLE);
    await expect(pane.locator('h3')).toBeVisible();

    await segments.getByRole('button', { name: /^In work/ }).click();
    await expect(title).toHaveText('In work');
    await expect(page.locator('app-sheet [pane]')).toBeHidden();
    await expectAccessible(page, 'app-prepare-page');
  });
});

for (const look of [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
  { name: 'phone-dark', colorScheme: 'dark', viewport: { width: 390, height: 844 } },
] as const) {
  test.describe(`Prepare CV check, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('looks as agreed in work and when ready', async ({ page }) => {
      await startInWorkWithCheck(page);
      const pane = screen(page).pane;

      await expect(pane.locator('app-cv-check')).toHaveScreenshot(
        `prepare-cv-check-work-${look.name}.png`,
        { mask: await dayMasks(page, { 'app-prepare-pane app-cv-check h4 small': 140 }) },
      );
      await page.goto('/prepare?list=ready');
      await expect(pane.locator('app-cv-check .chip')).toHaveCount(3);
      await expect(pane.locator('app-cv-check')).toHaveScreenshot(
        `prepare-cv-check-ready-${look.name}.png`,
      );
      await expectAccessible(page, 'app-prepare-page');
    });
  });
}
