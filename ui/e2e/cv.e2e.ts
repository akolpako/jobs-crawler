import { type APIRequestContext, type Page } from '@playwright/test';
import { dayMasks, expect, expectAccessible, expectStructure, SERVER, test } from './fixtures';

/**
 * Your CV on Prepare end to end: the server reads an invented PDF built here, checks it without a model and asks the
 * provider of the end-to-end server (`E2eModelClient`) for recommendations; nothing leaves the machine.
 */
const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
/** A key the provider of the end-to-end server answers with its rate limit. */
const BUSY_KEY = 'sk-ant-e2e-invented-0000-busy';
const FILE_NAME = 'CV_Mira_Beispiel.pdf';

const CV_LINES = [
  'Mira Beispiel',
  'Software Engineer with a passion for clean code',
  'mira.beispiel@example.com',
  'PROFILE',
  'Backend engineer with nine years on the JVM, the last four in payments.',
  'EXPERIENCE',
  'Senior Software Engineer, Halvorsen Logistics AG, 03/2021 - present',
  'Designed the event model of the billing platform.',
  'Software Engineer, Brennwald Insurance, 03/2018 - 02/2021',
  'EDUCATION',
  'MSc Computer Science, Example University, 2016',
  'SKILLS',
  'Java, Spring, Kafka, PostgreSQL',
];

/** A one-page PDF of `lines` in Helvetica, written byte by byte so the test needs no file of its own. */
function inventedPdf(lines: readonly string[]): Buffer {
  const text = lines.map((line) => `(${line}) '`).join(' ');
  const content = `BT /F1 11 Tf 72 760 Td 15 TL ${text} ET`;
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    `<< /Length ${content.length} >>\nstream\n${content}\nendstream`,
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = objects.map((object, at) => {
    const offset = pdf.length;
    pdf += `${at + 1} 0 obj\n${object}\nendobj\n`;
    return offset;
  });
  const xref = pdf.length;
  const entries = offsets.map((offset) => `${String(offset).padStart(10, '0')} 00000 n \n`);
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n${entries.join('')}`;
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return Buffer.from(pdf, 'latin1');
}

const PDF = { name: FILE_NAME, mimeType: 'application/pdf', buffer: inventedPdf(CV_LINES) };

async function saveKey(request: APIRequestContext, key: string): Promise<void> {
  expect((await request.put(`${SERVER}/api/model/key`, { data: { key } })).ok()).toBe(true);
}

/** The CV as changed in another tab: another file than {@link PDF}. */
const CHANGED_PDF = { ...PDF, buffer: inventedPdf([...CV_LINES, 'Kubernetes']) };

/** What another tab does: uploads a CV through the API, as the first one or over `version`. */
async function uploadElsewhere(
  request: APIRequestContext,
  version?: number,
  file = PDF,
): Promise<number> {
  const query = version === undefined ? '' : `?version=${version}`;
  const response = await request.post(`${SERVER}/api/cv${query}`, { multipart: { file } });
  expect(response.ok()).toBe(true);
  return (await response.json()).cv.version;
}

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
    await expect(card).toContainText('Vacancies wait in Prepare');
    await card.getByRole('link', { name: 'Your CV' }).click();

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
