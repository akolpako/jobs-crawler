import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, LONG_ROLE, SERVER, stored, test } from './fixtures';

/** The id of the rated new vacancy with the long role in `E2eData`. */
async function vacancyId(request: APIRequestContext): Promise<string> {
  const response = await request.get(`${SERVER}/api/vacancies?q=Settlement`);
  expect(response.ok()).toBe(true);
  const found = (await response.json()).items.find(
    (item: { role: string }) => item.role === LONG_ROLE,
  );
  expect(found).toBeDefined();
  return found.id;
}

async function openVacancy(page: Page, id: string): Promise<void> {
  await page.goto(`/vacancy/${id}`);
  await expect(page.locator('app-vacancy-page h1')).toHaveText(LONG_ROLE);
}

async function shortlistOnServer(request: APIRequestContext, id: string): Promise<void> {
  const response = await request.patch(`${SERVER}/api/vacancies/${id}/status`, {
    data: { status: 'shortlisted' },
  });
  expect(response.ok()).toBe(true);
}

/** The writes on vacancies the page sends: decisions and the watch list. */
function writeRequests(page: Page): string[] {
  const sent: string[] = [];
  page.on('request', (one) => {
    if (one.method() !== 'GET' && one.url().includes('/api/vacancies/')) sent.push(one.url());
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

const actions = (page: Page) => page.locator('app-vacancy-page [list] > .actions');
const question = (page: Page) => page.getByRole('alertdialog', { name: 'Mark as applied?' });

test.describe('Vacancy, a repeated press', () => {
  test('a double click on Shortlist shortlists and does not mark applied', async ({
    page,
    request,
  }) => {
    const id = await vacancyId(request);
    const sent = writeRequests(page);
    await openVacancy(page, id);

    await actions(page)
      .getByRole('button', { name: /Shortlist/ })
      .dblclick();

    await expect(page.locator('.notice-ok')).toHaveText(/^Shortlisted\./);
    await expect(actions(page).getByRole('button', { name: 'Mark applied' })).toBeVisible();
    await expect(question(page)).toHaveCount(0);
    await expect.poll(async () => (await stored(request, id)).status).toBe('shortlisted');
    expect(sent).toHaveLength(1);
  });

  test('asks before Mark applied, and Cancel leaves it shortlisted', async ({ page, request }) => {
    const id = await vacancyId(request);
    await shortlistOnServer(request, id);
    await openVacancy(page, id);
    const mark = actions(page).getByRole('button', { name: 'Mark applied' });

    await mark.click();
    await expect(question(page)).toContainText(
      `${LONG_ROLE} at Helvetic Payments AG moves to Applied, dated today. This cannot be taken back.`,
    );
    await expectAccessible(page, 'app-confirm');
    await question(page).getByRole('button', { name: 'Cancel' }).click();
    await expect(question(page)).toHaveCount(0);
    await expect(mark).toBeFocused();
    expect((await stored(request, id)).status).toBe('shortlisted');

    await mark.click();
    await question(page).getByRole('button', { name: 'Mark applied' }).click();

    await expect(page.locator('.notice-ok')).toContainText('Applied');
    await expect.poll(async () => (await stored(request, id)).status).toBe('applied');
  });
});

test.describe('Vacancy, a double tap on a phone', () => {
  test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

  test('shortlists once, asks nothing and stays on the page', async ({ page, request }) => {
    const id = await vacancyId(request);
    const sent = writeRequests(page);
    await openVacancy(page, id);

    await doubleTap(page, actions(page).getByRole('button', { name: /Shortlist/ }));

    await expect(page.locator('.notice-ok')).toHaveText(/^Shortlisted\./);
    await expect(page).toHaveURL(new RegExp(`/vacancy/${id}$`));
    await expect(question(page)).toHaveCount(0);
    await expect(page.getByRole('menu')).toHaveCount(0);
    await expect.poll(async () => (await stored(request, id)).status).toBe('shortlisted');
    expect(sent).toHaveLength(1);
  });
});

for (const theme of ['light', 'dark'] as const) {
  test.describe(`Vacancy, ${theme} theme`, () => {
    test.use({ colorScheme: theme, viewport: { width: 1440, height: 900 } });

    test('shows a decision still in flight as agreed', async ({ page, request }) => {
      const id = await vacancyId(request);
      const release = await holdStatus(page);
      await openVacancy(page, id);
      const shortlist = actions(page).getByRole('button', { name: /Shortlist/ });

      await shortlist.focus();
      await page.keyboard.press('Enter');

      await expect(shortlist).toHaveAttribute('aria-busy', 'true');
      await expect(shortlist).toBeFocused();
      await expect(actions(page).getByRole('button', { name: /Reject/ })).toHaveAttribute(
        'aria-disabled',
        'true',
      );
      const box = (await actions(page).boundingBox())!;
      await expect(page).toHaveScreenshot(`vacancy-busy-${theme}.png`, {
        clip: { x: box.x - 8, y: box.y - 8, width: box.width + 16, height: box.height + 16 },
      });
      await expectAccessible(page, 'app-vacancy-page [list] > .actions');
      release();
      await expect(actions(page).getByRole('button', { name: 'Mark applied' })).not.toHaveAttribute(
        'aria-busy',
      );
    });
  });
}

test.describe('Vacancy, closed as unseen and shown again', () => {
  test('tells both in its history', async ({ page, request }) => {
    const response = await request.get(`${SERVER}/api/vacancies?q=Cloud+Engineer`);
    expect(response.ok()).toBe(true);
    const [found] = (await response.json()).items;

    await page.goto(`/vacancy/${found.id}`);

    const history = page.locator('app-vacancy-page app-timeline');
    await expect(history).toContainText('Closed: no search showed it for 30 days');
    await expect(history).toContainText('Shown in a search again');
  });
});

test.describe('Vacancy filtered by the card', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('shows the rule, its quote and no text, and returns for the text', async ({
    page,
    request,
  }) => {
    const role = 'Backend Engineer (German C1)';
    const response = await request.get(`${SERVER}/api/vacancies?q=German+C1`);
    const found = (await response.json()).items.find(
      (item: { role: string }) => item.role === role,
    );
    await page.goto(`/vacancy/${found.id}`);
    const vacancy = page.locator('app-vacancy-page');

    await expect(vacancy.locator('h1')).toHaveText(role);
    await expect(vacancy).toContainText('Filtered by the card.');
    await expect(vacancy.locator('app-quote')).toContainText('German C1');
    await expect(vacancy.locator('app-vacancy-text')).toHaveText('The text was not loaded.');
    await expect(vacancy).toContainText('Filtered out by the card: Language');
    await expectAccessible(page, 'app-vacancy-page');
    await expect(page).toHaveScreenshot('vacancy-filtered-by-card-phone.png', { fullPage: true });

    await actions(page).getByRole('button', { name: 'Return to the queue' }).click();

    await expect(vacancy).toContainText('Back in the queue: the next collection loads the text.');
    await expect(vacancy).toContainText('Back in the queue for its text');
    await expect(vacancy.locator('app-vacancy-text')).toContainText('Not loaded yet.');
  });
});
