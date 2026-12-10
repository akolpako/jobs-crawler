import { type APIRequestContext, type Page } from '@playwright/test';
import {
  dayMasks,
  expect,
  expectAccessible,
  expectKeysClearOfPane,
  expectStructure,
  SERVER,
  test,
} from './fixtures';

/** A moment after every application of the tests was sent, so the year and the days read the same on any day. */
const FIRST_DEC_ZURICH = new Date('2026-12-01T10:00:00+01:00');
const READY_ROLE = 'Staff Software Engineer, Customer Data';
const COMPANIES = [
  'Brunnmatt Systems AG',
  'Seeland Versicherung',
  'Bachtel Digital',
  'Hasli Bank AG',
];
const ROLES = ['Senior Backend Engineer', 'Java Developer (80–100%)', 'Software Architect'];

interface Stored {
  readonly id: string;
  readonly version: number;
  readonly role: string;
}

/** The ISO day `n` days after 1 Sep 2026. */
function daySince1Sep(n: number): string {
  return new Date(Date.UTC(2026, 8, 1 + n)).toISOString().slice(0, 10);
}

async function register(
  request: APIRequestContext,
  body: Record<string, unknown>,
): Promise<Stored> {
  const response = await request.post(`${SERVER}/api/applications`, { data: body });
  expect(response.status()).toBe(201);
  return response.json();
}

async function addEvent(
  request: APIRequestContext,
  stored: Stored,
  event: Record<string, unknown>,
): Promise<void> {
  const response = await request.patch(`${SERVER}/api/applications/${stored.id}`, {
    data: { version: stored.version, event },
  });
  expect(response.status()).toBe(200);
}

/**
 * 60 applications sent one a day from 1 Sep 2026, the newest first in the list: the newest an interview with a note,
 * one rejected; the rest wait. Returns them oldest first.
 */
async function sixtyApplications(request: APIRequestContext): Promise<Stored[]> {
  const stored: Stored[] = [];
  for (let n = 0; n < 60; n++) {
    stored.push(
      await register(request, {
        company: COMPANIES[n % COMPANIES.length],
        role: `${ROLES[n % ROLES.length]} ${n + 1}`,
        appliedAt: daySince1Sep(n),
        channel: n % 2 === 0 ? 'jobs.ch' : null,
        link: n % 3 === 0 ? `https://www.jobs.ch/en/vacancies/detail/e2e-${n}/` : null,
        notePath: n === 59 ? '/Users/me/Documents/applications/Hasli Bank/Hasli Bank.md' : null,
        files:
          n === 59
            ? [
                {
                  kind: 'cv',
                  path: '/Users/me/Documents/applications/Hasli Bank/CV_Andrea_Muster.pdf',
                },
              ]
            : null,
      }),
    );
  }
  await addEvent(request, stored[59], {
    at: daySince1Sep(62),
    status: 'interview',
    note: 'Recruiter call with Mia Keller.',
  });
  await addEvent(request, stored[58], { at: daySince1Sep(61), status: 'rejected', note: null });
  return stored;
}

function screen(page: Page) {
  return {
    rows: page.locator('app-applied-page app-data-table tbody tr'),
    current: page.locator('app-applied-page app-data-table tr.is-current'),
    pager: page.locator('app-applied-page app-pager .dt-foot > span').first(),
    pane: page.locator('app-applied-pane'),
  };
}

test.describe('Applied', () => {
  test('pages the applications and starts the next page on its first row', async ({ page }) => {
    await sixtyApplications(page.request);
    const { rows, current, pager, pane } = screen(page);

    await page.goto('/applied');
    await expect(rows).toHaveCount(50);
    await expect(pager).toHaveText('1–50 of 59, newest sent first');
    await expect(page.locator('app-toolbar .seg button')).toHaveText([
      /Open\s*59/,
      /Follow up\s*\d+/,
      /Closed\s*1/,
      /All\s*60/,
    ]);
    await expect(current.locator('.role')).toHaveText(`${ROLES[59 % 3]} 60`);
    await rows.nth(3).click();
    await expect(page).toHaveURL(/\?id=/);

    await page.getByRole('button', { name: 'Next' }).click();

    await expect(pager).toHaveText('51–59 of 59, newest sent first');
    await expect(rows).toHaveCount(9);
    await expect(current).toHaveCount(1);
    await expect(pane.locator('h3')).toHaveText(await current.locator('.role').innerText());
    await expect(page).toHaveURL(/\/applied$/);
  });

  test('opens an application of the address on the second page', async ({ page }) => {
    const stored = await sixtyApplications(page.request);
    const { current, pager, pane } = screen(page);

    await page.goto(`/applied?id=${stored[2].id}`);

    await expect(pager).toHaveText('51–59 of 59, newest sent first');
    await expect(current.locator('.role')).toHaveText(stored[2].role);
    await expect(pane.locator('h3')).toHaveText(stored[2].role);
  });

  test('shows a closed application under All', async ({ page }) => {
    const stored = await sixtyApplications(page.request);

    await page.goto(`/applied?id=${stored[58].id}`);

    await expect(page.locator('app-toolbar .seg button[aria-pressed="true"]')).toHaveText(/All/);
    await expect(screen(page).pane.locator('.state-note')).toContainText('Rejected is final.');
  });

  test('shows the application marked in Prepare', async ({ page }) => {
    const { current, pane } = screen(page);
    await page.goto('/prepare?list=apply');
    await page.locator('app-pick-list li', { hasText: READY_ROLE }).locator('.pick').click();
    const prepare = page.locator('app-prepare-pane');
    await expect(prepare.locator('h3')).toHaveText(READY_ROLE);
    await prepare.getByRole('button', { name: 'Mark applied' }).click();
    await page
      .getByRole('alertdialog', { name: 'Mark as applied?' })
      .getByRole('button', { name: 'Mark applied' })
      .click();

    await prepare.locator('.state-note').getByRole('link', { name: 'Applied' }).click();

    await expect(page).toHaveURL(/\/applied\?id=[0-9a-f]{24}$/);
    await expect(current.locator('.role')).toHaveText(READY_ROLE);
    await expect(pane.locator('app-kv dd').last()).toHaveText('from Prepare');
    await expect(pane.locator('app-files .path')).toHaveCount(4);
  });

  test('says nothing was sent yet and leads to Prepare', async ({ page }) => {
    await page.goto('/applied');

    await expect(page.locator('app-empty-state h3')).toHaveText('Nothing sent yet');
    await expect(page.locator('app-metrics')).toHaveCount(0);
    await expectAccessible(page, 'app-applied-page');
    await page.getByRole('button', { name: 'Go to Prepare' }).click();
    await expect(page).toHaveURL(/\/prepare/);
  });

  test('says the list did not load and reads it again', async ({ page }) => {
    await sixtyApplications(page.request);
    await page.route('**/api/applications?**', (route) => route.fulfill({ status: 503, body: '' }));

    await page.goto('/applied');
    const error = page.locator('.load-error');
    await expect(error.locator('h3')).toHaveText('Could not read the applications');
    await expectAccessible(page, 'app-applied-page');

    await page.unroute('**/api/applications?**');
    await error.getByRole('button', { name: 'Try again' }).click();

    await expect(screen(page).rows).toHaveCount(50);
  });

  test('keeps the parts of the table and the pane', async ({ page }) => {
    await sixtyApplications(page.request);
    await page.clock.setFixedTime(FIRST_DEC_ZURICH);

    await page.goto('/applied');
    await expect(screen(page).rows).toHaveCount(50);

    await expectStructure(page.locator('app-applied-page app-toolbar'), 'applied-toolbar.aria.yml');
    await expectStructure(
      page.locator('app-applied-page app-data-table tbody tr').first(),
      'applied-row.aria.yml',
    );
    await expectStructure(screen(page).pane, 'applied-pane.aria.yml');
  });
});

test.describe('Applied, changes', () => {
  test('adds a final status after the question and shows it under All', async ({ page }) => {
    const stored = await sixtyApplications(page.request);
    const { pane } = screen(page);
    await page.goto(`/applied?id=${stored[57].id}`);
    await expect(pane.locator('h3')).toHaveText(stored[57].role);

    await pane.getByRole('button', { name: 'Add an event' }).click();
    const form = pane.getByRole('form', { name: 'New event' });
    await expectStructure(form, 'applied-event-form.aria.yml');
    await expectAccessible(page, 'app-applied-page');
    await form.getByLabel('Status').selectOption('rejected');
    await form.getByRole('textbox', { name: 'Note' }).fill('Position filled internally.');
    await form.getByRole('button', { name: 'Add the event' }).click();
    const question = page.getByRole('alertdialog', { name: 'Mark as rejected?' });
    await expect(question).toContainText('afterwards only notes can be added');
    await question.getByRole('button', { name: 'Add the event' }).click();

    await expect(pane.locator('.done')).toHaveText(/^Added: Rejected, \d+ \w+\.$/);
    await expect(page.locator('app-toolbar .seg button[aria-pressed="true"]')).toHaveText(/All/);
    await expect(pane.locator('.state-note')).toContainText('Rejected is final.');
    await expect(pane.getByRole('button', { name: 'Add a note' })).toBeVisible();
    await expect(pane.locator('app-timeline li').first()).toContainText(
      'Position filled internally.',
    );
  });

  test('edits the channel and the salary in place', async ({ page }) => {
    const stored = await sixtyApplications(page.request);
    const { pane } = screen(page);
    await page.goto(`/applied?id=${stored[56].id}`);
    await expect(pane.locator('h3')).toHaveText(stored[56].role);

    await pane.getByRole('button', { name: 'Edit details' }).click();
    const form = pane.getByRole('form', { name: 'Details' });
    await expectStructure(form, 'applied-details-form.aria.yml');
    await expect(form.getByLabel('Channel')).toHaveValue('jobs.ch');
    await form.getByLabel('Channel').fill('');
    await form.getByLabel('Salary').fill('CHF 150k asked');
    await form.getByRole('button', { name: 'Save' }).click();

    await expect(pane.locator('.done')).toHaveText('Saved.');
    await expect(pane.locator('app-kv dd').nth(2)).toHaveText('not recorded');
    await expect(pane.locator('app-kv dd').nth(3)).toHaveText('CHF 150k asked');
  });

  test('registers an application and finds it stored on the second try', async ({ page }) => {
    await sixtyApplications(page.request);
    const { current } = screen(page);
    await page.goto('/applied');
    await expect(screen(page).rows).toHaveCount(50);

    await page.getByRole('button', { name: 'Register an application' }).click();
    const dialog = page.getByRole('dialog', { name: 'Register an application' });
    await expectStructure(dialog, 'applied-register.aria.yml');
    await expectAccessible(page, 'app-register-dialog');
    await dialog.getByLabel('Company').fill('Grünwald & Söhne');
    await dialog.getByLabel('Role').fill('Platform Engineer');
    await dialog.getByRole('button', { name: 'Register' }).click();

    await expect(dialog).toBeHidden();
    await expect(page.locator('.line-msg')).toHaveText(
      /^Registered: Grünwald & Söhne, Platform Engineer, sent \d+ \w+\.$/,
    );
    await expect(current.locator('.role')).toHaveText('Platform Engineer');

    await page.getByRole('button', { name: 'Register an application' }).click();
    await dialog.getByLabel('Company').fill('Grunwald & Sohne');
    await dialog.getByLabel('Role').fill('platform engineer');
    await dialog.getByRole('button', { name: 'Register' }).click();
    await expect(dialog.locator('.state-note')).toContainText(
      'Stored already: Grünwald & Söhne, Platform Engineer',
    );
    await dialog.getByRole('button', { name: 'Show it' }).click();

    await expect(dialog).toBeHidden();
    await expect(current.locator('.role')).toHaveText('Platform Engineer');
  });

  test('keeps the note after a 409 and shows the application as stored now', async ({ page }) => {
    const stored = await sixtyApplications(page.request);
    const { pane } = screen(page);
    await page.goto(`/applied?id=${stored[57].id}`);
    await expect(page.locator('app-toolbar .seg button[aria-pressed="true"]')).toHaveText(/Open/);
    await pane.getByRole('button', { name: 'Add an event' }).click();
    const form = pane.getByRole('form', { name: 'New event' });
    await form.getByRole('textbox', { name: 'Note' }).fill('Called the recruiter.');
    await addEvent(page.request, stored[57], { status: 'rejected', note: null });

    await form.getByRole('button', { name: 'Add the event' }).click();

    await expect(form.getByRole('alert')).toContainText(
      'The pane shows it as stored now; your note is kept.',
    );
    await expect(page.locator('app-toolbar .seg button[aria-pressed="true"]')).toHaveText(/All/);
    await expect(form.getByRole('textbox', { name: 'Note' })).toHaveValue('Called the recruiter.');
    await expect(form.getByLabel('Status').locator('option')).toHaveText(['Note only']);
    await expect(pane.locator('app-kv')).toContainText('Rejected');
  });
});

/** The form of a new event and the registration, in the looks a screen is checked in. */
const FORM_LOOKS = [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
] as const;

for (const look of FORM_LOOKS) {
  test.describe(`Applied forms, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('look as agreed and pass the accessibility checks', async ({ page }) => {
      await sixtyApplications(page.request);
      await page.clock.setFixedTime(FIRST_DEC_ZURICH);
      await page.goto('/applied');
      await expect(screen(page).rows).toHaveCount(50);
      const { pane } = screen(page);

      await pane.getByRole('button', { name: 'Add an event' }).click();
      const form = pane.getByRole('form', { name: 'New event' });
      await form.getByLabel('Status').selectOption('interview');
      await expect(form).toHaveScreenshot(`applied-event-${look.name}.png`);
      await expectAccessible(page, 'app-applied-pane');

      await page.getByRole('button', { name: 'Register an application' }).click();
      const dialog = page.getByRole('dialog', { name: 'Register an application' });
      await dialog.getByText('Note and files').click();
      await expect(dialog).toHaveScreenshot(`applied-register-${look.name}.png`);
      await expectAccessible(page, 'app-register-dialog');
    });
  });
}

const LOOKS = [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'narrow', colorScheme: 'light', viewport: { width: 1240, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
  { name: 'phone-dark', colorScheme: 'dark', viewport: { width: 390, height: 844 } },
] as const;

for (const look of LOOKS) {
  test.describe(`Applied, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('looks as agreed and passes the accessibility checks', async ({ page }) => {
      await sixtyApplications(page.request);
      await page.clock.setFixedTime(FIRST_DEC_ZURICH);

      await page.goto('/applied');
      await expect(screen(page).rows).toHaveCount(50);

      const quiet = await dayMasks(page, {
        // Only the rows above the key hints: a mask is drawn over whatever covers its element.
        ...(look.viewport.width > 600
          ? { 'app-applied-page tbody tr:nth-child(-n+9) .when': 130 }
          : {}),
        'app-applied-pane app-kv dd:nth-of-type(2)': 150,
        'app-applied-pane .state-note b': 150,
      });
      await expect(page).toHaveScreenshot(`applied-${look.name}.png`, { mask: quiet });
      await expectAccessible(page, 'app-applied-page');
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
    });
  });
}

test.describe('Applied between 1180 and 1300px', () => {
  test.use({ viewport: { width: 1240, height: 900 } });

  test('leaves the day sent to the pane, so the table does not scroll in its frame', async ({
    page,
  }) => {
    await sixtyApplications(page.request);
    await page.goto('/applied');
    await expect(screen(page).rows).toHaveCount(50);

    await expect(page.locator('app-data-table th', { hasText: 'Sent' })).toBeHidden();
    const frame = page.locator('app-applied-page .dt-wrap');
    expect(await frame.evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0);
  });
});

for (const width of [1180, 1440]) {
  test.describe(`Applied at ${width}px, keys hidden`, () => {
    test.use({ viewport: { width, height: 500 } });

    test('keeps the Keys button clear of the end of the pane', async ({ page }) => {
      await sixtyApplications(page.request);
      await page.goto('/applied');
      await expect(screen(page).rows).toHaveCount(50);
      await page.keyboard.press('?');

      await expectKeysClearOfPane(page);
    });
  });
}
