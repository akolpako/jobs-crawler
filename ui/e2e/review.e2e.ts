import { type Locator, type Page } from '@playwright/test';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectCutAfterTwoLines,
  expectCutInOneLine,
  expectOneRow,
  expectReadsInFull,
  expectStructure,
  expectWithin,
  LONG_REASON,
  LONG_ROLE,
  ReviewScreen,
  tapOutside,
  stored,
  test,
} from './fixtures';

test.describe('Review', () => {
  let review: ReviewScreen;

  test.beforeEach(async ({ page }) => {
    review = new ReviewScreen(page);
  });

  test('opens on the first band, highest score first, with the current row in the pane', async () => {
    await review.open();

    await expect(review.tab('Green')).toHaveAttribute('aria-selected', 'true');
    await expect(review.rows.locator('.role')).toHaveText([
      LONG_ROLE,
      'Lead Java Engineer',
      'Senior Backend Engineer (Java)',
    ]);
    await expect(review.current).toContainText(LONG_ROLE);
    await expect(review.pane.locator('h3')).toHaveText(LONG_ROLE);
    await expect(review.pane.locator('app-chip .chip').first()).toHaveText('Plus: Staff scope');
    await expect(review.pane.locator('app-chip .chip').first()).toHaveAttribute(
      'aria-description',
      /^Role scope: ownership of services/,
    );
    await expect(review.pane).toContainText('Card and instant payment processor');
    await expect(review.pane).toContainText('Own the architecture of the settlement services');
  });

  test('says the red flag of the company in the bubble of its minus and leaves out a company without a brief', async () => {
    await review.open('yellow');
    await review.row('Senior Java Developer').click();
    const chip = review.pane.locator('app-chip .minus', { hasText: 'Recent layoffs' });

    await expect(chip).toHaveAttribute(
      'aria-description',
      'Company red flag: Cut 120 jobs in engineering',
    );
    await expect(review.pane.locator('h4')).not.toContainText(['Company']);
    await expect(review.pane.locator('app-company-card')).toHaveCount(0);
  });

  test('at 1440px five facts of the pane stand in one row', async () => {
    await review.open('green');
    const facts = review.pane.locator('app-fact-grid dl');
    await expect(facts.locator(':scope > div')).toHaveCount(4);
    await expect(facts).toContainText('EUR 96–120k');

    await facts.evaluate((grid) => grid.append(grid.children[0].cloneNode(true)));

    await expect(facts.locator(':scope > div')).toHaveCount(5);
    await expectOneRow(facts, ':scope > div');
  });

  test('walks a band with j and k', async () => {
    await review.open('green');

    await review.press('j', 'j');
    await expect(review.current).toContainText('Senior Backend Engineer (Java)');
    await expect(review.pane.locator('h3')).toHaveText('Senior Backend Engineer (Java)');

    await review.press('j');
    await expect(review.current).toContainText('Senior Backend Engineer (Java)');

    await review.press('k');
    await expect(review.current).toContainText('Lead Java Engineer');
    await expect(review.pane.locator('h3')).toHaveText('Lead Java Engineer');
  });

  test('shortlists with s: the row stays dimmed, the cursor moves on, the server has it', async ({
    request,
  }) => {
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);

    await review.press('s');

    const decided = review.row(LONG_ROLE);
    await expect(decided).toHaveClass(/is-decided/);
    await expect(decided).toContainText('Shortlisted.');
    await expect(review.current).toContainText('Lead Java Engineer');
    await expect(review.count('Green')).toHaveText('2');
    await expect.poll(async () => (await stored(request, id)).status).toBe('shortlisted');

    await review.press('k');
    await expect(review.current).toContainText('Lead Java Engineer');
  });

  test('rejects with x and a reason number', async ({ request }) => {
    await review.open('yellow');
    const id = await review.idOf('Senior Java Developer');

    await review.press('x');
    await expect(review.reasons).toBeVisible();
    await expect(review.reasons.getByRole('button')).toHaveText([
      '1 Role',
      '2 Level',
      '3 Country',
      '4 Office',
      '5 Language',
      '6 Employment',
      '7 Domain',
      '8 Salary below minimum',
      '9 Consulting or body leasing',
      'Commute',
      'Frontend share',
      'Company red flag',
      'Other',
      'Esc Cancel',
    ]);

    await review.press('9');

    await expect(review.reasons).toBeHidden();
    await expect(review.row('Senior Java Developer')).toContainText(
      'Rejected: consulting or body leasing.',
    );
    await expect(review.current).toContainText('Java Engineer');
    await expect(review.count('Yellow')).toHaveText('1');
    await expect
      .poll(async () => stored(request, id))
      .toMatchObject({ status: 'rejected', rejectReason: 'minus_2' });
  });

  test('Esc closes the reasons without a decision', async ({ request }) => {
    await review.open('yellow');
    const id = await review.idOf('Senior Java Developer');

    await review.press('x');
    await expect(review.reasons).toBeVisible();
    await review.press('Escape');

    await expect(review.reasons).toBeHidden();
    await expect(review.current).toContainText('Senior Java Developer');
    await expect(review.count('Yellow')).toHaveText('2');
    expect((await stored(request, id)).status).toBe('new');
  });

  test('w puts a vacancy of a band on the watch list, which shows it once the band is left', async ({
    page,
    request,
  }) => {
    await review.open('yellow');
    const id = await review.idOf('Senior Java Developer');

    await review.press('w');

    await expect(review.row('Senior Java Developer')).toContainText(
      'Watched. It moves to the Watch list.',
    );
    await expect.poll(async () => stored(request, id)).toMatchObject({ watched: true });
    await review.press('4');
    await expect(page).toHaveURL(/list=watch/);
    await expect(review.row('Senior Java Developer')).toBeVisible();
  });

  test('w takes a vacancy of a watched company back to its band, the company stays watched', async ({
    page,
    request,
  }) => {
    await review.open('watch');
    const id = await review.idOf('Software Engineer, Infrastructure');
    await expect(review.pane).toContainText('Company watched');
    await expect(review.pane).toContainText('Why Green');

    await review.press('w');

    await expect(page.getByRole('heading', { name: 'Watch list is clear' })).toBeVisible();
    await expect.poll(async () => stored(request, id)).toMatchObject({ watched: false });
    await review.press('1');
    await expect(page).toHaveURL(/list=green/);
    await expect(review.row('Software Engineer, Infrastructure')).toBeVisible();
  });

  test('a cleared list offers the next list with open rows', async ({ page }) => {
    await review.open('red');

    await review.press('s');

    await expect(page.getByRole('heading', { name: 'Red is clear' })).toBeVisible();
    const next = page.getByRole('button', { name: 'Go to Watch list (1)' });
    await expect(next).toBeVisible();
    await expect(review.pane).toHaveCount(0);

    await next.click();

    await expect(page).toHaveURL(/list=watch/);
    await expect(review.current).toContainText('Software Engineer, Infrastructure');
    await expect(review.pane).toContainText('Company watched');
  });

  test('switches lists with h, l, numbers and clicks, keeping the decided rows away', async ({
    page,
  }) => {
    await review.open('green');
    await review.press('s');

    await review.press('l');
    await expect(page).toHaveURL(/list=yellow/);
    await expect(review.tab('Yellow')).toHaveAttribute('aria-selected', 'true');
    await expect(review.current).toContainText('Senior Java Developer');

    await review.press('4');
    await expect(page).toHaveURL(/list=watch/);

    await review.press('h');
    await expect(page).toHaveURL(/list=red/);

    await review.tab('Green').click();
    await expect(page).toHaveURL(/list=green/);
    await expect(review.rows).toHaveCount(2);
    await expect(review.current).toContainText('Lead Java Engineer');
    await expect(page.locator('app-review-progress')).toContainText('5');
  });

  test('marks the quotes of minuses in the text, and a minus chip moves to its quote', async ({
    page,
  }) => {
    await review.open('red');
    const quote = review.pane.locator('mark.minus', { hasText: 'Half of the work is Angular' });
    await expect(quote).toHaveAttribute('data-label', /Full-stack/);
    await expect(review.pane.locator('mark.minus')).toHaveCount(2);

    await review.pane
      .getByRole('button', { name: /Minus: Half Angular.*Show in the text/ })
      .click();
    await expect(quote).toBeFocused();

    await review.press('o');
    await expect(page).toHaveURL(/\/vacancy\//);
    await expect(page.locator('app-vacancy-text mark.minus')).toHaveCount(2);
  });

  test('a click anywhere on a row selects it in the pane; only Open opens the vacancy', async ({
    page,
  }) => {
    await review.open('green');
    const second = review.rows.nth(1);
    const role = (await second.locator('.role').textContent())!;

    await second.locator('.role').click();
    await expect(page).toHaveURL(/\/review/);
    await expect(second).toHaveAttribute('aria-current', 'true');
    await expect(review.pane.locator('h3')).toHaveText(role);

    await review.rows.nth(0).locator('app-row-counts').click();
    await expect(review.rows.nth(0)).toHaveAttribute('aria-current', 'true');

    await review.pane.getByRole('button', { name: /Open/ }).click();
    await expect(page).toHaveURL(/\/vacancy\//);
  });

  test('takes a decision back with u, right after it and on a selected decided row', async ({
    request,
  }) => {
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);
    const status = async () => (await stored(request, id)).status;
    const row = review.row(LONG_ROLE);

    await review.press('s');
    await expect.poll(status).toBe('shortlisted');
    await expect(review.current).not.toContainText(LONG_ROLE);
    await review.press('u');

    await expect(row).not.toHaveClass(/is-decided/);
    await expect(row).toHaveAttribute('aria-current', 'true');
    await expect(row).toBeFocused();
    await expect.poll(status).toBe('new');

    await review.press('x');
    await expect(review.reasons).toBeVisible();
    await review.press('9');
    await expect.poll(status).toBe('rejected');
    await expect(review.current).not.toContainText(LONG_ROLE);
    await review.press('u');

    await expect(row).not.toHaveClass(/is-decided/);
    await expect(row).toHaveAttribute('aria-current', 'true');
    await expect(review.count('Green')).toHaveText('3');
    await expect.poll(status).toBe('new');

    await review.press('s');
    await expect.poll(status).toBe('shortlisted');
    await row.click();
    await expect(review.pane).toContainText('Shortlisted.');
    await review.press('u');

    await expect(row).not.toHaveClass(/is-decided/);
    await expect(review.current).toContainText(LONG_ROLE);
    await expect(review.count('Green')).toHaveText('3');
    await expect.poll(status).toBe('new');
  });

  test('a double click on Shortlist and a held s each decide one row', async ({ page }) => {
    const sent = statusRequests(page);
    await review.open('green');

    await review.pane.getByRole('button', { name: /Shortlist/ }).dblclick();
    await expect(review.row(LONG_ROLE)).toHaveClass(/is-decided/);
    await expect(review.current).toContainText('Lead Java Engineer');
    await page.keyboard.down('s');
    await page.keyboard.down('s');
    await page.keyboard.down('s');
    await page.keyboard.up('s');

    await expect(review.row('Lead Java Engineer')).toHaveClass(/is-decided/);
    await expect(review.row('Senior Backend Engineer (Java)')).not.toHaveClass(/is-decided/);
    await expect(review.count('Green')).toHaveText('1');
    expect(sent).toHaveLength(2);
  });

  test('Enter on Shortlist and Enter on another control 200 ms later both act', async ({
    page,
  }) => {
    const sent = statusRequests(page);
    await review.open('green');
    const digest = page.getByRole('link', { name: 'Digest', exact: true });
    await review.pane.getByRole('button', { name: /Shortlist/ }).focus();

    await page.keyboard.press('Enter');
    await digest.focus();
    await page.waitForTimeout(200);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/digest/);
    expect(sent).toHaveLength(1);
  });

  test('Enter on Shortlist and Enter on Reject 200 ms later open the reasons', async ({ page }) => {
    const sent = statusRequests(page);
    await review.open('green');
    await review.pane.getByRole('button', { name: /Shortlist/ }).focus();

    await page.keyboard.press('Enter');
    await expect(review.current).toContainText('Lead Java Engineer');
    await page.waitForTimeout(200);
    await review.pane.getByRole('button', { name: /^Reject/ }).focus();
    await page.keyboard.press('Enter');

    await expect(review.reasons).toBeVisible();
    expect(sent).toHaveLength(1);
  });

  test('keeps the focus on the busy Undo of a decision still in flight, which works once it is answered', async ({
    page,
    request,
  }) => {
    const sent = statusRequests(page);
    const release = await holdStatus(page);
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);
    const undo = review.row(LONG_ROLE).getByRole('button', { name: /Undo/ });

    await review.press('s');
    await undo.focus();
    await review.press('Enter');

    await expect(undo).toHaveAttribute('aria-busy', 'true');
    await expect(undo).toBeFocused();
    expect(sent).toHaveLength(1);
    release();
    await expect(undo).not.toHaveAttribute('aria-busy');
    await expect(undo).toBeFocused();
    await review.press('Enter');

    await expect(review.row(LONG_ROLE)).not.toHaveClass(/is-decided/);
    await expect.poll(async () => (await stored(request, id)).status).toBe('new');
    expect(sent).toHaveLength(2);
  });

  test('Rejected lists the vacancies turned down lately and sends one back to Review', async ({
    page,
    request,
  }) => {
    await review.open('rejected');
    const id = await review.idOf('Java Consultant, Banking');
    await expect(review.current.locator('app-pill')).toContainText(LONG_REASON);
    await expect(review.pane).toContainText(`Rejected: ${LONG_REASON.toLowerCase()}`);
    await expect(page.locator('app-review-progress')).toHaveCount(0);
    await expectAccessible(page, 'app-review-page');

    await review.press('u');

    await expect.poll(async () => (await stored(request, id)).status).toBe('new');
    await expect(page.getByRole('heading', { name: 'Nothing rejected lately' })).toBeVisible();
  });

  test('at every width a long reason in Rejected is cut and leaves the role whole', async ({
    page,
  }) => {
    for (const width of [1440, 1024, 390]) {
      await test.step(`${width}px`, async () => {
        await page.setViewportSize({ width, height: 900 });
        await review.open('rejected');
        const rejected = review.row('Java Consultant, Banking');

        await expectReadsInFull(rejected.locator('.role'));
        await expectCutInOneLine(rejected.locator('app-pill .text'), `Rejected: ${LONG_REASON}`);
        await expect(rejected.locator('.date')).toHaveText(/^\d{1,2} [A-Z][a-z]{2}$/);
        await expectWithin(rejected.locator('.head'), '.title, app-pill, .date');
      });
    }
  });

  test('the Vacancy screen sends a shortlisted vacancy back to Review', async ({
    page,
    request,
  }) => {
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);
    await review.press('s');
    await expect.poll(async () => (await stored(request, id)).status).toBe('shortlisted');

    await page.goto(`/vacancy/${id}`);
    await page.getByRole('button', { name: 'Back to Review' }).click();

    await expect(page.getByText('Back in Review')).toBeVisible();
    expect((await stored(request, id)).status).toBe('new');
  });
});

test.describe('Review, narrow', () => {
  test('at 1024px the lists are one row of tabs and a long role ends after two lines', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1024, height: 900 });
    const review = new ReviewScreen(page);
    await review.open('green');
    await expect(review.pane).toContainText('Own the architecture of the settlement services');

    await expectOneRow(review.lists, '[role=tab], .other-btn');
    await expectCutAfterTwoLines(review.row(LONG_ROLE).locator('.role'), LONG_ROLE);
    await expect(page).toHaveScreenshot('review-1024.png');
  });

  test('at 900px the other lists open from a menu above the sheet', async ({ page }) => {
    await page.setViewportSize({ width: 900, height: 800 });
    const review = new ReviewScreen(page);
    await review.open('green');
    await expectOneRow(review.lists, '[role=tab], .other-btn');

    await review.other.focus();
    await review.press('Enter');
    await expect(review.menu).toBeVisible();
    await expect(review.menu.getByRole('menuitemradio', { name: /Watch list/ })).toBeFocused();
    const item = review.menu.getByRole('menuitemradio').first();
    await item.focus();
    await expect(item).toHaveCSS('outline-style', 'solid');
    await expect(item).toHaveCSS('outline-width', '2px');
    await expectAccessible(page, 'app-list-nav');
    await review.press('Escape');
    await expect(review.menu).toBeHidden();
    await expect(review.other).toBeFocused();

    await review.other.click();
    await review.menu.getByRole('menuitemradio', { name: /Watch list/ }).click();
    await expect(review.menu).toBeHidden();
    await expect(review.other).toContainText('Watch list');
    await expect(review.current).toContainText('Software Engineer, Infrastructure');

    await review.current.click();
    await review.press('h');
    await expect(review.tab('Red')).toHaveAttribute('aria-selected', 'true');
  });

  test('at 1000px a click on a row shows it in the pane, three columns stay', async ({ page }) => {
    await page.setViewportSize({ width: 1000, height: 800 });
    const review = new ReviewScreen(page);
    await review.open('green');

    await review.row('Lead Java Engineer').click();

    await expect(review.pane).toContainText('Lead Java Engineer');
    await expect(review.current.locator('app-vacancy-preview.compact')).toHaveCount(0);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      1000,
    );
  });

  test('under 900px the current row expands in place instead of the pane', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({ width: 800, height: 800 });
    const review = new ReviewScreen(page);
    await review.open('green');
    const id = await review.idOf(LONG_ROLE);

    await expect(review.pane).toHaveCount(0);
    await expect(review.current.locator('app-vacancy-preview.compact')).toBeVisible();
    await expect(review.current.locator('app-chip .chip').first()).toHaveAttribute(
      'aria-description',
      /^Role scope: ownership of services/,
    );

    await review.current.getByRole('button', { name: /Reject/ }).click();
    await review.reasons.getByRole('button', { name: 'Frontend share' }).click();

    await expect(review.row(LONG_ROLE)).toContainText('Rejected: frontend share.');
    await expect(review.current.locator('app-vacancy-preview.compact')).toBeVisible();
    await expect(review.current).toContainText('Lead Java Engineer');
    await expect.poll(async () => (await stored(request, id)).status).toBe('rejected');
  });

  test('on a phone the lists are one row of compact tabs, the other lists in a menu', async ({
    page,
  }) => {
    const errors: string[] = [];
    page.on('console', (message) => {
      if (message.type() === 'error') errors.push(message.text());
    });
    page.on('pageerror', (error) => errors.push(error.message));
    await page.setViewportSize({ width: 390, height: 844 });
    const review = new ReviewScreen(page);
    await review.open('green');

    await expectOneRow(review.lists, '[role=tab], .other-btn');
    await expect(review.tab('Green').locator('.name')).toBeVisible();
    await expect(review.tab('Yellow')).toHaveAccessibleName(/Yellow/);
    await expect(review.tab('Yellow').locator('.name')).toHaveCSS('width', '1px');
    await review.other.click();
    await review.menu.getByRole('menuitemradio', { name: /Watch list/ }).click();
    await expectOneRow(review.lists, '[role=tab], .other-btn');
    await review.tab('Yellow').click();
    await expect(review.current).toContainText('Senior Java Developer');
    await review.tab('Yellow').blur();
    await expect(page.locator('.tip-bubble')).toBeHidden();
    // The red flag's date follows today's date.
    await expect(page).toHaveScreenshot('review-phone.png', {
      mask: [page.locator('app-red-flag')],
    });

    await review.other.click();
    await review.menu.getByRole('menuitemradio', { name: /Watch list/ }).click();
    await expect(review.other.locator('.name')).toHaveText('Watch list');
    await review.other.click();
    await review.menu.getByRole('menuitemradio', { name: /Possible duplicates/ }).click();
    await expect(review.other.locator('.name')).toHaveText('Possible duplicates');
    expect(errors).toEqual([]);
  });
});

test.describe('Review, on a phone', () => {
  test.beforeEach(async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
  });

  test('gives the counts of a row and the stage links a press of 40px', async ({ page }) => {
    const review = new ReviewScreen(page);
    await review.open('green');

    await expectPressOf(review.rows.first().locator('app-row-counts .press'));
    await expectPressOf(page.locator('app-pipeline ol.strip > li > a:not(.run)'));
  });
});

async function expectPressOf(targets: Locator): Promise<void> {
  const boxes = await targets.evaluateAll((elements) =>
    elements.map((element) => {
      const { width, height } = element.getBoundingClientRect();
      return { width, height };
    }),
  );
  expect(boxes.length).toBeGreaterThan(0);
  expect(boxes.every(({ width, height }) => width >= 40 && height >= 40)).toBe(true);
}

test.describe('Review, folded help', () => {
  let review: ReviewScreen;

  test.beforeEach(async ({ page }) => {
    review = new ReviewScreen(page);
  });

  test('starts with the hint and the strip folded, keeps them open after a reload and folds them again', async ({
    page,
  }) => {
    await review.open('green');
    const hint = page.getByRole('button', { name: 'Your turn' });
    const strip = page.getByLabel('Keys', { exact: true });
    await expect(hint).toHaveAttribute('aria-expanded', 'false');
    await expect(strip).toHaveCount(0);
    await hint.click();
    await review.press('?');
    await expect(strip).toBeVisible();

    await page.reload();

    await expect(hint).toHaveAttribute('aria-expanded', 'true');
    await expect(strip).toBeVisible();
    await expect(strip).toContainText('? hide');
    await expect(review.current).toContainText(LONG_ROLE);
    await review.press('j');
    await expect(review.current).toContainText('Lead Java Engineer');
    await hint.click();
    await page.getByRole('button', { name: 'Hide key hints' }).click();
    await expect(hint).toHaveAttribute('aria-expanded', 'false');
    await expect(strip).toHaveCount(0);
  });

  test('keeps the Keys button clear of the end of the pane', async ({ page }) => {
    await review.open('green');
    const show = page.getByRole('button', { name: 'Keys', exact: true });
    const pane = page.locator('app-sheet section.pane');

    await expect(pane).toHaveCSS('padding-bottom', '56px');
    const button = await show.boundingBox();
    const box = await pane.boundingBox();
    expect(button?.y).toBeGreaterThan((box?.y ?? 0) + (box?.height ?? 0) - 56);
  });

  test('shows no hint, strip or Keys button at 390px', async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await review.open('green');
    await review.press('?');

    await expect(page.locator('app-stage-hint')).toBeHidden();
    await expect(page.locator('app-key-hints button')).toBeHidden();
  });
});

test.describe('Review, structure', () => {
  test('keeps the parts of the lists, the rows and the pane', async ({ page }) => {
    const review = new ReviewScreen(page);
    await review.open('green');
    await expect(review.pane).toContainText('Own the architecture of the settlement services');

    await expectStructure(review.lists, 'review-lists.aria.yml');
    await expectStructure(page.locator('app-vacancy-list'), 'review-rows.aria.yml');
    await expectStructure(review.pane, 'review-pane.aria.yml');
  });
});

test.describe('Review, a double tap on a phone', () => {
  test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

  test('changes only the vacancy tapped and stays on Review', async ({ page, request }) => {
    const writes = writeRequests(page);
    const review = new ReviewScreen(page);
    await review.open('green');
    const first = await review.idOf(LONG_ROLE);
    const second = await review.idOf('Lead Java Engineer');

    await test.step('a reason', async () => {
      await review.current.getByRole('button', { name: /Reject/ }).tap();
      await doubleTap(page, review.reasons.getByRole('button', { name: /Level/ }));

      await expect(review.row(LONG_ROLE)).toContainText('Rejected: level.');
      await expect(review.current).toContainText('Lead Java Engineer');
      await expect(review.row('Lead Java Engineer')).not.toHaveClass(/is-decided/);
      await expectNothingElse(page, review);
    });

    await test.step('Undo in the row', async () => {
      await doubleTap(page, review.row(LONG_ROLE).getByRole('button', { name: /Undo/ }));

      await expect(review.row(LONG_ROLE)).not.toHaveClass(/is-decided/);
      await expect.poll(async () => (await stored(request, first)).status).toBe('new');
      await expectNothingElse(page, review);
    });

    await test.step('Watch', async () => {
      await review.row('Lead Java Engineer').locator('.head').tap();
      await expect(review.row('Lead Java Engineer')).toHaveAttribute('aria-current', 'true');
      await doubleTap(page, review.row('Lead Java Engineer').getByRole('button', { name: /Watch/ }));

      await expect(review.row('Lead Java Engineer')).toHaveClass(/is-decided/);
      await expect.poll(async () => (await stored(request, second)).watched).toBe(true);
      await expect(review.row('Senior Backend Engineer (Java)')).not.toHaveClass(/is-decided/);
      await expectNothingElse(page, review);
    });

    expect(writes).toHaveLength(3);
  });
});

/** The second tap opened nothing and left nothing: no reasons, no bubble, no menu, still on Review. */
async function expectNothingElse(page: Page, review: ReviewScreen): Promise<void> {
  await expect(page).toHaveURL(/\/review\?list=green$/);
  await expect(review.reasons).toHaveCount(0);
  await expect(page.locator('.tip-bubble')).toHaveCount(0);
  await expect(page.getByRole('menu')).toHaveCount(0);
}

/** Two taps at the middle of the control as it stands before the first, as a finger does. */
async function doubleTap(page: Page, control: Locator): Promise<void> {
  await expect(control).toBeVisible();
  const box = await control.boundingBox();
  expect(box).not.toBeNull();
  const x = box!.x + box!.width / 2;
  const y = box!.y + box!.height / 2;
  await page.touchscreen.tap(x, y);
  await page.touchscreen.tap(x, y);
}

/** The writes on vacancies the page sends: decisions, undos and the watch list. */
function writeRequests(page: Page): string[] {
  const sent: string[] = [];
  page.on('request', (one) => {
    if (one.method() !== 'GET' && one.url().includes('/api/vacancies/')) sent.push(one.url());
  });
  return sent;
}

for (const theme of ['light', 'dark'] as const) {
  test.describe(`Review, ${theme} theme`, () => {
    test.use({ colorScheme: theme });

    test.describe('by touch at 390px', () => {
      test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

      test('a tap anywhere in the touch area of a chip opens its own bubble, which quotes its rule', async ({
        page,
      }) => {
        const review = new ReviewScreen(page);
        await review.open('green');
        const chip = review.current.locator('app-chip .plus').first();
        await expect(chip).toHaveText('Plus: Staff scope');
        // The bubble stands at its chip: tapped while the row still opens, it is drawn a fraction of a pixel off.
        await expect
          .poll(() => review.current.evaluate((row) => row.getAnimations({ subtree: true }).length))
          .toBe(0);
        await tapOutside(chip, 'below');

        await expect(page.locator('.tip-bubble')).toHaveText(/^Role scope: ownership of services/);
        await expect(page).toHaveScreenshot(`review-chip-phone-${theme}.png`);
        await expectAccessible(page, 'app-review-page, .tip-bubble');
      });
    });

    test('looks as agreed, with the bubble of the score and with the hint and the strip open', async ({
      page,
    }) => {
      const review = new ReviewScreen(page);
      const openGreen = async () => {
        await review.open('green');
        await expect(review.pane).toContainText('Own the architecture of the settlement services');
      };

      await test.step('folded', async () => {
        await openGreen();
        await expectReadsInFull(review.row(LONG_ROLE).locator('.role'));
        await expect(page).toHaveScreenshot(`review-${theme}.png`);
        await expectAccessible(page, 'app-review-page');
      });

      await test.step('the bubble of the score, from the keyboard', async () => {
        await openGreen();
        await review.pane.locator('app-score .score').focus();
        await expect(page.locator('.tip-bubble')).toBeVisible();
        await expect(page.locator('.tip-bubble')).toContainText('=');
        await expect(page).toHaveScreenshot(`review-bubble-${theme}.png`);
        await expectAccessible(page, 'app-review-page, .tip-bubble');
        await expect(page.locator('app-review-page [title]')).toHaveCount(0);
      });

      // Last: the hint and the strip stay open after a reload.
      await test.step('the stage hint and the key strip', async () => {
        await openGreen();
        await page.getByRole('button', { name: 'Your turn' }).click();
        await page.getByRole('button', { name: 'Keys', exact: true }).click();
        await expect(page.getByRole('button', { name: 'Hide key hints' })).toBeFocused();
        await expect(page).toHaveScreenshot(`review-help-open-${theme}.png`);
        await expectAccessible(page, 'app-review-page');
      });
    });

    test('shows a decision still in flight as agreed', async ({ page }) => {
      const review = new ReviewScreen(page);
      const release = await holdStatus(page);
      await review.open('green');
      await review.press('s');
      const undo = review.row(LONG_ROLE).getByRole('button', { name: /Undo/ });
      await undo.focus();

      await expect(undo).toHaveAttribute('aria-busy', 'true');
      await expect(page).toHaveScreenshot(`review-busy-${theme}.png`);
      await expectAccessible(page, 'li[app-vacancy-row] .outcome, app-sheet app-vacancy-preview');
      release();
      await expect(undo).not.toHaveAttribute('aria-busy');
    });

    test('says 0 on a band cleared by its last decision, selected or not', async ({ page }) => {
      const review = new ReviewScreen(page);
      await review.open('red');
      const count = review.tab('Red').locator('.n');

      for (const viewport of [{ width: 390, height: 844 }, page.viewportSize()!]) {
        await test.step(`at ${viewport.width}px`, async () => {
          await page.setViewportSize(viewport);
          await review.tab('Red').click();
          if (await review.current.count()) await review.press('s');
          await expect(count).toHaveText('0');
          await expectAccessible(page, 'app-list-nav');
          await review.tab('Green').click();
          await expect(count).toHaveText('0');
          if (viewport.width < 900) await expectOneRow(review.lists, '[role=tab], .other-btn');
          await expectAccessible(page, 'app-list-nav');
        });
      }
    });

    test('shows Rejected as agreed', async ({ page }) => {
      const review = new ReviewScreen(page);
      await review.open('yellow');
      await review.press('x');
      await expect(review.reasons).toBeVisible();
      await review.press('9');
      await review.tab('Rejected').click();
      await expect(review.rows).toHaveCount(2);

      const dates = await dayMasks(page, { 'li[app-vacancy-row] .date': 56 });
      await expect(page).toHaveScreenshot(`review-rejected-${theme}.png`, {
        mask: [...dates, review.pane.locator('.decided'), page.locator('app-red-flag')],
      });
      await expectAccessible(page, 'app-review-page');
    });

    test('explains a mark of the criteria in a bubble as agreed', async ({ page }) => {
      const review = new ReviewScreen(page);
      await review.open('yellow');
      await review.row('Java Engineer').click();
      const marks = review.pane.locator('app-chip .mark');
      await expect(marks).toHaveCount(2);
      await marks.first().hover();
      await expect(page.locator('.tip-bubble')).toBeVisible();
      await expect(page.locator('.tip-bubble')).toHaveText('The office mode is not stated');

      await expect(page).toHaveScreenshot(`review-mark-${theme}.png`, {
        mask: [page.locator('app-red-flag')],
      });
      await expectAccessible(page, 'app-review-page');
    });

    test('marks the quotes of minuses as agreed', async ({ page }) => {
      const review = new ReviewScreen(page);
      await review.open('red');
      await review.pane.locator('mark.minus').nth(1).hover();

      await expect(page).toHaveScreenshot(`review-minus-quotes-${theme}.png`);
      await expectAccessible(page, 'app-review-page');
    });
  });
}

/** The decisions and undos the page sends, as they leave the browser. */
function statusRequests(page: Page): string[] {
  const sent: string[] = [];
  page.on('request', (one) => {
    if (one.method() === 'PATCH' && one.url().endsWith('/status')) sent.push(one.url());
  });
  return sent;
}

/** Holds the answers to decisions until the returned function is called; later ones pass at once. */
async function holdStatus(page: Page): Promise<() => void> {
  let release: (() => void) | undefined;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/api/vacancies/*/status', async (route) => {
    await held;
    await route.continue();
  });
  return () => release?.();
}

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

test.describe('Review, the server not reachable', () => {
  test('says a failed read in one problem row with Retry', async ({ page }) => {
    await page.route('**/api/review', (route) => route.abort());
    await page.goto('/review');
    const problem = page.locator('app-review-page app-load-problem [role=alert]');

    await expect(problem).toHaveText(/The server is not reachable\.\s*Retry/);
    await expect(page.locator('app-review-page .pane-empty')).toHaveCount(0);
    await expect(page).toHaveScreenshot('review-unreachable-light.png');
    await expectAccessible(page, 'app-review-page');

    await page.unroute('**/api/review');
    await problem.getByRole('button', { name: 'Retry' }).click();

    await expect(problem).toHaveCount(0);
    await expect(page.locator('li[app-vacancy-row]').first()).toBeVisible();
  });
});

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Review, ${look}, nothing to show`, () => {
    test.use(options);

    test('says an empty list once, with a 0 on the bands only', async ({ page }) => {
      await everyListEmpty(page);
      await page.goto('/review');

      await expect(page.locator('app-review-page app-empty-state')).toHaveCount(1);
      await expect(page.locator('app-review-page .pane-empty')).toHaveCount(0);
      await expect(page.locator('app-list-nav [role=tab] .n')).toHaveText(['0', '0', '0']);
      await expect(page.locator('app-list-nav .other-btn .n')).toHaveCount(0);
      await expect(page.locator('app-review-progress')).toHaveCount(0);
      await expect(page).toHaveScreenshot(`review-empty-${look}.png`);
      await expectAccessible(page, 'app-review-page');
    });
  });
}

async function everyListEmpty(page: Page): Promise<void> {
  await page.route('**/api/review', async (route) => {
    const response = await route.fetch();
    const review: { lists: object[] } = await response.json();
    await route.fulfill({
      response,
      json: { ...review, lists: review.lists.map((list) => ({ ...list, count: 0, rows: [] })) },
    });
  });
}
