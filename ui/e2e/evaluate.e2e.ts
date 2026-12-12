import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectKeysClearOfPane,
  expectStructure,
  LONG_ROLE,
  tapOutside,
  test,
} from './fixtures';

/** Evaluate on the fixed vacancies of `E2eData`: every view is a list and a pane (step 2.21). */
function screen(page: Page) {
  const list = page.locator('app-pick-list');
  return {
    rows: list.locator('li'),
    current: list.locator('li.is-current'),
    pane: page.locator('app-sheet [pane]'),
  };
}

/** Evaluate → Filtered with the vacancy `E2eData` filtered out by two rules selected. */
async function openTwoRules(page: Page): Promise<void> {
  await page.goto('/evaluate?view=filtered');
  await screen(page).rows.filter({ hasText: 'Junior Java Developer' }).click();
  await expect(screen(page).pane.locator('h3')).toHaveText('Junior Java Developer');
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
    await expect(pane.locator('app-rating-why h4')).toContainText('Why Green');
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

    await page.keyboard.press('o');
    await expect(page).toHaveURL(/\/vacancy\//);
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

    await expect(current.locator('app-pill')).toHaveText('Level, Language');
    await expect(pane.locator('app-quote cite')).toHaveText(['Level', 'Language']);
    await expect(pane.locator('app-kv')).toContainText('Rules');
    await expect(pane.locator('app-vacancy-text mark')).toHaveText([
      'Junior Java Developer',
      'Fliessend Deutsch (C1) ist Pflicht',
    ]);
    await expectAccessible(page, 'app-evaluate-page');
  });

  test('waiting and runs are lists with a pane too', async ({ page }) => {
    await page.goto('/evaluate?view=waiting');
    await expect(page.locator('app-sheet .listcol h2')).toHaveText('Wait for evaluation');
    await expect(page.locator('app-sheet [pane]')).toBeAttached();

    await page.goto('/evaluate?view=runs');
    await expect(page.locator('app-sheet .listcol h2')).toHaveText('Runs');
    await expect(page.locator('app-sheet [pane]')).toBeAttached();
  });
});

test.describe('Evaluate, structure', () => {
  test('keeps the parts of the rated rows and the pane', async ({ page }) => {
    const { current, rows, pane } = screen(page);
    await page.goto('/evaluate?view=rated&key=green');
    await expect(current).toContainText(LONG_ROLE);
    await expect(pane.locator('app-rating-why h4')).toContainText('Why Green');

    await expectStructure(rows.locator('xpath=..'), 'evaluate-rows.aria.yml');
    await expectStructure(pane, 'evaluate-pane.aria.yml');
  });
});

test.describe('Evaluate on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('picks the view, then its band, from two rows', async ({ page }) => {
    const { current } = screen(page);
    await page.goto('/evaluate?view=filtered');
    const nav = page.locator('app-screen-nav .levels');

    await nav
      .locator('.segments')
      .getByRole('button', { name: /^Rated/ })
      .click();
    await expect(page).toHaveURL(/view=rated/);
    await nav
      .locator('.chips')
      .getByRole('button', { name: /^Green/ })
      .click();
    await expect(page).toHaveURL(/key=green/);
    await expect(current).toContainText(LONG_ROLE);
    await expect(nav.locator('.chips [aria-current=page]')).toContainText('Green');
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
