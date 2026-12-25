import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectKeysClearOfPane,
  expectStructure,
  FRIDAY_13_NOV_ZURICH,
  layoutShifts,
  LONG_ROLE,
  SERVER,
  shiftScore,
  tapOutside,
  touchHeight,
  test,
} from './fixtures';

const BY_CARD = 'Backend Engineer (German C1)';

/**
 * Evaluate on the fixed vacancies of `E2eData`: every view is a list and a pane, which a phone opens under the current
 * row.
 */
function screen(page: Page) {
  const list = page.locator('app-eval-list');
  return {
    rows: list.locator('li'),
    current: list.locator('li.is-current'),
    pane: page.locator('app-sheet [pane], app-eval-list .details'),
  };
}

/** Evaluate → Filtered with the vacancy `E2eData` filtered out by two rules selected. */
async function openTwoRules(page: Page): Promise<void> {
  await page.goto('/evaluate?view=filtered');
  await screen(page).rows.filter({ hasText: 'Junior Java Developer' }).click();
  await expect(screen(page).pane.locator('h3')).toHaveText('Junior Java Developer');
}

/** Evaluate → Filtered with the vacancy `E2eData` filtered out by its card selected. */
async function openByCard(page: Page): Promise<void> {
  await page.goto('/evaluate?view=filtered');
  await screen(page).rows.filter({ hasText: BY_CARD }).click();
  await expect(screen(page).pane.locator('h3')).toHaveText(BY_CARD);
}

test.describe('Evaluate', () => {
  test('rated: a band as a list with scores, the current row in the pane and in the query', async ({
    page,
  }) => {
    const { rows, current, pane } = screen(page);
    await page.goto('/evaluate?view=rated&key=green');

    await expect(rows.locator('.role')).toHaveText([
      LONG_ROLE,
      'Lead Java Engineer',
      'Senior Backend Engineer (Java)',
      'Staff Software Engineer, Customer Data',
    ]);
    await expect(rows.first().locator('app-score')).toBeVisible();
    await expect(current).toContainText(LONG_ROLE);
    await expect(pane.locator('h3')).toHaveText(LONG_ROLE);
    await expect(pane.locator('.why h4')).toContainText('Why Green');
    await expect(pane.locator('app-chip .chip').first()).toHaveText('Plus: Staff scope');
    await expect(pane.locator('app-chip .chip').first()).toHaveAttribute(
      'aria-description',
      /^Role scope: ownership of services/,
    );
    await expectAccessible(page, 'app-evaluate-page');

    await page.keyboard.press('j');
    await expect(page).toHaveURL(/id=/);
    await expect(current).toContainText('Lead Java Engineer');
    await expect(pane.locator('h3')).toHaveText('Lead Java Engineer');

    await page.reload();
    await expect(current).toContainText('Lead Java Engineer');

    await page.keyboard.press('k');
    await expect(current).toContainText(LONG_ROLE);

    await current.focus();
    await page.keyboard.press('ArrowDown');
    await expect(current).toContainText('Lead Java Engineer');
    await expect(current).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(current).not.toBeFocused();
    await expect(rows.nth(2)).not.toBeFocused();

    await page.keyboard.press('o');
    await expect(page).toHaveURL(/\/vacancy\//);
  });

  test('rated: the segments count what they list, and Review counts what is still new', async ({
    page,
    request,
  }) => {
    const { rows } = screen(page);
    const { evaluate, review } = await (await request.get(`${SERVER}/api/pipeline`)).json();
    const still = Object.values<number>(review.byGroup).reduce((sum, n) => sum + n, review.watched);
    await page.goto('/evaluate?view=rated');
    const segment = (name: string) => page.locator('app-rated-view .seg button', { hasText: name });

    await expect(segment('All')).toHaveText(`All ${evaluate.rated}`);
    await expect(segment('Still new')).toHaveText(`Still new ${still}`);
    await expect(segment('Decided')).toHaveText(`Decided ${evaluate.rated - still}`);
    await expect(rows).toHaveCount(evaluate.rated);

    await segment('Decided').click();
    await expect(rows).toHaveCount(evaluate.rated - still);
  });

  test('rated: the quotes of minuses are marked and a minus chip moves to its quote', async ({
    page,
  }) => {
    const { pane } = screen(page);
    await page.goto('/evaluate?view=rated&key=red');

    const quote = pane.locator('mark.minus', { hasText: 'Half of the work is Angular' });
    await expect(pane.locator('mark.minus')).toHaveCount(2);
    await pane.getByRole('button', { name: /Minus: Half Angular.*Show in the text/ }).click();
    await expect(quote).toBeFocused();
  });

  test('filtered: a vacancy of two rules shows both in its row, a quote of each and both marked', async ({
    page,
  }) => {
    await openTwoRules(page);
    const { current, pane } = screen(page);

    await expect(current.locator('app-pill')).toHaveText(['Level', 'German C1']);
    await expect(pane.locator('app-chip .chip')).toHaveText(['Minus: Level', 'Minus: German C1']);
    await expect(pane.locator('app-chip .chip').nth(1)).toHaveAttribute(
      'aria-description',
      /^Language\. Rejects when: /,
    );
    await expect(pane.locator('app-quote')).toHaveText([
      'Junior Java Developer',
      'Fliessend Deutsch (C1) ist Pflicht',
    ]);
    await expect(pane.locator('app-fact-grid')).toContainText('Filtered');
    await expect(pane.locator('app-vacancy-text mark')).toHaveText([
      'Junior Java Developer',
      'Fliessend Deutsch (C1) ist Pflicht',
    ]);
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('filtered: the numbers in the menu are those of the lists they open, the card ones too', async ({
    page,
  }) => {
    const { rows } = screen(page);
    await page.goto('/evaluate?view=filtered');
    const menu = page.locator('app-evaluate-page');

    for (const [entry, count] of [
      ['Filtered', 2],
      ['Language', 2],
      ['Level', 1],
    ] as const) {
      const button = menu.getByRole('button', { name: new RegExp(`^${entry} ${count}$`) });
      await button.click();
      await expect(button).toHaveAttribute('aria-current', /.+/);
      await expect(rows).toHaveCount(count);
    }
  });

  test('filtered by the card: the rule, its quote and no text, and back in the queue for the text', async ({
    page,
  }) => {
    await openByCard(page);
    const { rows, pane } = screen(page);

    await expect(pane).toContainText('Filtered by the card.');
    await expect(pane.locator('app-chip .chip')).toHaveText(['Minus: Language']);
    await expect(pane.locator('app-quote')).toHaveText(['German C1']);
    await expect(pane.locator('app-vacancy-text')).toHaveText('The text was not loaded.');
    await expectAccessible(page, 'app-evaluate-page');

    await pane.getByRole('button', { name: 'Return to the queue' }).click();

    await expect(page.locator('app-evaluate-page [aria-live]').first()).toContainText(
      `${BY_CARD} is back in the queue: the next collection loads its text.`,
    );
    await expect(rows.filter({ hasText: BY_CARD })).toHaveCount(0);
  });
});

/** Evaluate → Runs with the two runs of the agent: the filter step, with its refusals, is selected. */
async function openAgentRuns(page: Page): Promise<void> {
  await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
  await page.request.post(`${SERVER}/e2e/agent-runs`);
  await page.goto('/evaluate?view=runs');
  await expect(screen(page).pane.locator('app-kv').first()).toContainText('37 taken');
}

for (const look of ['light', 'dark', 'phone'] as const) {
  test.describe(`Evaluate, runs of the agent, ${look}`, () => {
    test.use({
      colorScheme: look === 'dark' ? 'dark' : 'light',
      hasTouch: look === 'phone',
      viewport: look === 'phone' ? { width: 390, height: 844 } : { width: 1440, height: 900 },
    });

    test('say what came of the vacancies and fold the refusals behind one line', async ({
      page,
    }) => {
      await openAgentRuns(page);
      const { pane } = screen(page);
      const rows = page.locator('app-run-list .runrow');
      const refusals = pane.locator('app-more details');
      const line = refusals.locator('summary');

      await expect(rows.locator('.sub')).toHaveText([
        '31 passed, 6 filtered',
        '62 rated, 10 filtered',
      ]);
      await expect(pane.locator('app-kv').first()).toContainText('37 taken: 31 passed, 6 filtered');
      await expect(pane.locator('.notice-error')).toHaveCount(0);
      await expect(line).toHaveText('The server sent back 2 answers; the agent corrected them');
      await expect(refusals.locator('p')).toHaveCount(2);
      await expect(refusals.locator('p').first()).toBeHidden();
      await expect(pane).toHaveScreenshot(`agent-run-${look}.png`);

      if (look === 'phone') {
        expect(await touchHeight(line)).toBeGreaterThanOrEqual(40);
      }
      await line.focus();
      await page.keyboard.press('Enter');
      await expect(refusals.locator('p').last()).toBeVisible();
      await expect(pane).toHaveScreenshot(`agent-run-refusals-${look}.png`);
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
        page.viewportSize()!.width,
      );
      await expectAccessible(page, 'app-evaluate-page');
    });
  });
}

test.describe('Evaluate, typed address', () => {
  test('/evaluate/runs opens the runs of the evaluation', async ({ page }) => {
    await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
    await page.request.post(`${SERVER}/e2e/agent-runs`);
    await page.goto('/evaluate/runs');

    await expect(screen(page).pane.locator('app-kv').first()).toContainText('37 taken');
    await expect(page).toHaveURL(/\/evaluate\?view=runs$/);
  });
});

test.describe('Evaluate, structure', () => {
  test('keeps the parts of the rated rows and the pane', async ({ page }) => {
    const { current, rows, pane } = screen(page);
    await page.goto('/evaluate?view=rated&key=green');
    await expect(current).toContainText(LONG_ROLE);
    await expect(pane.locator('.why h4')).toContainText('Why Green');

    await expectStructure(rows.locator('xpath=..'), 'evaluate-rows.aria.yml');
    await expectStructure(pane, 'evaluate-pane.aria.yml');
  });
});

test.describe('Evaluate on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('picks a list from the tiles and a band from the menu of other lists', async ({ page }) => {
    const { current, pane } = screen(page);
    await page.goto('/evaluate?view=filtered');
    const nav = page.locator('app-screen-nav .menu-mode');

    await nav.getByRole('button', { name: /^Rated/ }).click();
    await expect(page).toHaveURL(/view=rated/);
    await nav.getByRole('button', { name: 'Other lists' }).click();
    await page.getByRole('menuitemradio', { name: /^Green/ }).click();
    await expect(page).toHaveURL(/key=green/);
    await expect(current).toContainText(LONG_ROLE);
    await expect(nav.locator('.other[aria-current=page]')).toContainText('Green');
    await expect(current.locator('.details .why h4')).toContainText('Why Green');
    await expect(page.locator('app-sheet [pane] h3')).toHaveCount(0);
    await expectAccessible(page, 'app-evaluate-page');
    await expect(page).toHaveScreenshot('evaluate-phone.png');
  });

  test('shows a vacancy of two rules with a quote of each', async ({ page }) => {
    await openTwoRules(page);
    await expect(page.locator('app-quote')).toHaveCount(2);
    await expectAccessible(page, 'app-evaluate-page');
    await expect(page).toHaveScreenshot('evaluate-filtered-two-rules-phone.png', {
      fullPage: true,
    });
  });

  test('shows a vacancy filtered by the card without its text', async ({ page }) => {
    await openByCard(page);
    await expect(page.locator('app-vacancy-text')).toHaveText('The text was not loaded.');
    await expectAccessible(page, 'app-evaluate-page');
    await expect(page).toHaveScreenshot('evaluate-filtered-by-card-phone.png', { fullPage: true });
  });

  for (const view of ['filtered', 'rated&key=green', 'waiting', 'runs']) {
    test(`moves nothing once its reads answer: ${view}`, async ({ page, request }) => {
      expect((await request.post(`${SERVER}/e2e/skipped`)).ok()).toBe(true);
      await page.goto(`/evaluate?view=${view}`);
      await expect(page.locator('app-eval-list li, app-run-list li').first()).toBeVisible();

      const shifts = await layoutShifts(page);
      expect(shiftScore(shifts), shifts.join('\n')).toBeLessThan(0.005);
    });
  }
});

test.describe('Evaluate, dark theme', () => {
  test.use({ colorScheme: 'dark' });

  test('passes the accessibility checks', async ({ page }) => {
    const { current } = screen(page);
    await page.goto('/evaluate?view=rated&key=green');
    await expect(current).toContainText(LONG_ROLE);
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('shows a vacancy of two rules with a quote of each', async ({ page }) => {
    await openTwoRules(page);
    await expect(page.locator('app-quote')).toHaveCount(2);
    await expectAccessible(page, 'app-evaluate-page');
    await expect(page).toHaveScreenshot('evaluate-filtered-two-rules-dark.png');
  });
});

for (const width of [1180, 1440]) {
  test.describe(`Evaluate at ${width}px, keys hidden`, () => {
    test.use({ viewport: { width, height: 500 } });

    test('keeps the Keys button clear of the end of the pane', async ({ page }) => {
      await openTwoRules(page);

      await expectKeysClearOfPane(page);
    });
  });
}

for (const theme of ['light', 'dark'] as const) {
  test.describe(`Evaluate by touch at 390px, ${theme} theme`, () => {
    test.use({ colorScheme: theme, hasTouch: true, viewport: { width: 390, height: 844 } });

    test('rated: the first tap of a quoted minus says its rule, the next shows its quote', async ({
      page,
    }) => {
      const { pane } = screen(page);
      await page.goto('/evaluate?view=rated&key=red');
      const quote = pane.locator('mark.minus', { hasText: 'Half of the work is Angular' });
      const chip = pane.getByRole('button', { name: /Minus: Half Angular.*Show in the text/ });
      expect(await touchHeight(chip)).toBeGreaterThanOrEqual(40);
      await chip.scrollIntoViewIfNeeded();
      await tapOutside(chip, 'above');

      await expect(page.locator('.tip-bubble')).toHaveText(/^Full-stack.* · Show in the text$/);
      await expect(quote).not.toBeFocused();
      await expect(page).toHaveScreenshot(`evaluate-rated-minus-tap-phone-${theme}.png`);
      await expectAccessible(page, 'app-evaluate-page, .tip-bubble');

      await chip.tap();
      await expect(quote).toBeFocused();
    });
  });
}
