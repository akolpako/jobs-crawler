import { type Page } from '@playwright/test';
import { BUSY_KEY, CHANGED_PDF, FILE_NAME, KEY, PDF, saveKey, uploadElsewhere } from './cv-testing';
import { dayMasks, expect, expectAccessible, expectStructure, test } from './fixtures';

function panel(page: Page) {
  return page.locator('app-cv-panel');
}

async function openCv(page: Page): Promise<void> {
  await page.goto('/prepare?list=cv');
  await expect(panel(page).locator('h2')).toHaveText('Your CV');
}

/** Chooses the invented PDF in the picker of Add CV. */
async function addCv(page: Page): Promise<void> {
  await panel(page).locator('input[type=file]').setInputFiles(PDF);
  await expect(panel(page).locator('.file b')).toHaveText(FILE_NAME);
}

test.describe('Your CV', () => {
  test('without a CV offers Add CV, violet in the side panel', async ({ page }) => {
    await openCv(page);

    await expect(panel(page).locator('.drop h3')).toHaveText('Add your CV');
    await expect(page.locator('app-screen-nav .rows button.want')).toHaveText('Add CV');
    await expectAccessible(page, 'app-prepare-page');
  });

  test('reads an uploaded PDF, says what an ATS sees and asks for a key', async ({ page }) => {
    await openCv(page);

    await addCv(page);

    await expect(page.locator('app-screen-nav .rows .note')).toHaveText(FILE_NAME);
    await expect(panel(page).locator('.file div span')).toContainText('PDF · 1 page');
    const findings = panel(page).locator('.findings li');
    await expect(findings.first()).toContainText('Read in full');
    await expect(findings.filter({ hasText: 'Fonts not embedded' })).toContainText('Helvetica');
    await expect(panel(page).locator('app-cv-advice')).toContainText(
      'Recommendations need an API key in Settings → AI.',
    );
    await expectAccessible(page, 'app-prepare-page');
  });

  test('shows the text as the parser reads it', async ({ page, request }) => {
    await uploadElsewhere(request);
    await openCv(page);

    await panel(page).getByRole('button', { name: 'Text', exact: true }).click();

    const window = page.getByRole('dialog', { name: 'Text of your CV as a parser reads it' });
    await expect(window.locator('pre')).toContainText('Designed the event model');
    await expectAccessible(page, 'app-cv-text-dialog');
    await page.keyboard.press('Escape');
    await expect(window).toBeHidden();
  });

  test("says the server's sentence when it refuses a file", async ({ page }) => {
    await openCv(page);

    await panel(page)
      .locator('input[type=file]')
      .setInputFiles({ name: 'cv.txt', mimeType: 'text/plain', buffer: Buffer.from('Mira') });

    await expect(panel(page).locator('.drop [role=alert]')).toContainText('PDF');
    await expect(panel(page).locator('.drop h3')).toHaveText('Add your CV');
  });

  test('says the CV changed in another tab on a replace and shows it as stored', async ({
    page,
    request,
  }) => {
    const first = await uploadElsewhere(request);
    await openCv(page);
    await uploadElsewhere(request, first, CHANGED_PDF);

    await panel(page).locator('input[type=file]').setInputFiles(PDF);
    const question = page.getByRole('alertdialog');
    await expect(question).toContainText('Replace your CV?');
    await question.getByRole('button', { name: 'Replace' }).click();

    await expect(panel(page).locator('.changed')).toContainText(
      'Your CV changed in another tab; it shows as stored now.',
    );
    await expectAccessible(page, 'app-prepare-page');
  });

  test('gets the general recommendations by itself after the upload with a key', async ({
    page,
    request,
  }) => {
    await saveKey(request, KEY);
    await openCv(page);

    await addCv(page);

    const advice = panel(page).locator('app-cv-advice');
    await expect(advice.locator('.recs li')).toContainText('(e2e)', { timeout: 15_000 });
    await expect(advice.locator('.recs q')).toContainText('Mira Beispiel');
    await expect(advice.getByRole('button', { name: 'Check again' })).toBeEnabled();
  });

  test('says Claude reads the CV while the call runs', async ({ page, request }) => {
    await uploadElsewhere(request);
    await page.route('**/api/cv', async (route) => {
      if (route.request().method() !== 'GET') return route.continue();
      const body = await (await route.fetch()).json();
      body.cv.review = { ...body.cv.review, state: 'running' };
      body.advice = { canRun: true, blockedBy: null, estimateUsd: 0.04 };
      return route.fulfill({ json: body });
    });

    await openCv(page);

    const advice = panel(page).locator('app-cv-advice');
    await expect(advice).toContainText('Claude is reading your CV…');
    await expect(advice.getByRole('button', { name: 'Get recommendations' })).toBeDisabled();
  });

  test('says the provider limits the key and offers Try again', async ({ page, request }) => {
    await saveKey(request, BUSY_KEY);
    await openCv(page);

    await addCv(page);

    const advice = panel(page).locator('app-cv-advice');
    await expect(advice).toContainText('Anthropic limits the requests of this key now.', {
      timeout: 15_000,
    });
    await expect(advice.getByRole('button', { name: 'Try again' })).toBeEnabled();
  });

  test('says CV advice is off once it is switched off in Settings → AI', async ({
    page,
    request,
  }) => {
    await saveKey(request, KEY);
    await page.goto('/settings/ai');
    await page.getByRole('checkbox', { name: 'CV advice' }).uncheck();
    await page.getByRole('button', { name: 'Save', exact: true }).click();
    await expect(page.locator('.notice-ok')).toHaveText('Saved.');

    await openCv(page);
    await addCv(page);

    await expect(panel(page).locator('app-cv-advice')).toContainText(
      'CV advice is off in Settings → AI',
    );
  });

  test('Digest leads to Your CV while vacancies wait in Prepare without a CV', async ({ page }) => {
    await page.goto('/digest');

    const card = page.locator('app-attention li', { hasText: 'no CV' });
    await expect(card).toContainText('There is no CV to check the vacancies of Prepare against.');
    await card.getByRole('link', { name: 'Add CV' }).click();

    await expect(page).toHaveURL(/\/prepare\?list=cv$/);
  });
});

for (const look of [
  { name: 'light', colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  { name: 'dark', colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  { name: 'phone', colorScheme: 'light', viewport: { width: 390, height: 844 } },
  { name: 'phone-dark', colorScheme: 'dark', viewport: { width: 390, height: 844 } },
] as const) {
  test.describe(`Your CV, ${look.name}`, () => {
    test.use({ colorScheme: look.colorScheme, viewport: look.viewport });

    test('looks as agreed without a CV and with one', async ({ page, request }) => {
      await openCv(page);
      await expect(page).toHaveScreenshot(`cv-empty-${look.name}.png`, { fullPage: true });

      await saveKey(request, KEY);
      await addCv(page);
      await expect(panel(page).locator('.recs li')).toHaveCount(1, { timeout: 15_000 });

      await expect(page).toHaveScreenshot(`cv-${look.name}.png`, {
        fullPage: true,
        mask: await dayMasks(page, {
          'app-cv-panel .file div span': 260,
          'app-cv-advice .foot span': 170,
        }),
      });
      await expectStructure(panel(page), 'cv-panel.aria.yml');
      await expectAccessible(page, 'app-prepare-page');
    });
  });
}
