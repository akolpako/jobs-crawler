import { readFile } from 'node:fs/promises';
import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, FRIDAY_13_NOV_ZURICH, SERVER, test } from './fixtures';

/**
 * Settings → Export / import on the test data: what is downloaded goes back in through the page, so the import
 * replaces the data with the same data and the next test starts from `E2eData` as always.
 */

async function open(page: Page): Promise<void> {
  await page.goto('/settings/export');
  await expect(page.getByRole('heading', { name: 'Export / import' })).toBeVisible();
}

/** The archive the row downloads, under a fixed name: the server names it by the day. Saved, as the browser is remote. */
async function download(page: Page, row: string, name: string) {
  const line = page.locator('.line').filter({ has: page.getByRole('heading', { name: row }) });
  const [file] = await Promise.all([
    page.waitForEvent('download'),
    line.getByRole('link', { name: 'Download' }).click(),
  ]);
  const saved = test.info().outputPath(name);
  await file.saveAs(saved);
  return { name, mimeType: 'application/zip', buffer: await readFile(saved) };
}

async function choose(page: Page, file: { name: string; mimeType: string; buffer: Buffer }) {
  await page.locator('input[type=file]').setInputFiles(file);
}

/**
 * How long the line after a whole database imported may take: the import answers once every collection is staged,
 * indexed and renamed over the old one. The workers' databases share one embedded MongoDB, which runs these catalog
 * changes one after another, so when every worker replaces its database at once the answer comes after about 1.4 s
 * times the number of workers instead of 1.4 s, past the 5 s of an expectation.
 */
const WHOLE_IMPORT_MS = 20_000;

async function criteriaVersion(request: APIRequestContext): Promise<number> {
  return (await (await request.get(`${SERVER}/api/criteria`)).json()).version;
}

async function source(request: APIRequestContext, id: string) {
  const sources = await (await request.get(`${SERVER}/api/sources`)).json();
  return sources.find((each: { id: string }) => each.id === id);
}

async function setEnabled(request: APIRequestContext, id: string, enabled: boolean) {
  const { keywords, locations, limits, cardCheck, version } = await source(request, id);
  const saved = await request.put(`${SERVER}/api/sources/${id}`, {
    data: { enabled, keywords, locations, limits, cardCheck, version },
  });
  expect(saved.ok()).toBe(true);
}

/** A configuration with jobs.ch on in the file and off here again, so importing it switches the site on. */
async function configurationSwitchingOnJobsCh(page: Page, request: APIRequestContext) {
  await setEnabled(request, 'jobsch', true);
  await open(page);
  const file = await download(page, 'Configuration', 'jobs-config.zip');
  await setEnabled(request, 'jobsch', false);
  return file;
}

const SWITCHES_ON_JOBS_CH =
  'The import switches on jobs.ch. It will be collected on the schedule by itself.';

test.describe('Settings, export and import', () => {
  test('imports the configuration it exported after the question', async ({ page, request }) => {
    await open(page);
    await choose(page, await download(page, 'Configuration', 'jobs-config.zip'));

    const preview = page.locator('app-import-preview');
    await expect(preview.locator('.kind')).toContainText('Configuration · exported');
    await expect(preview.getByRole('row', { name: /Criteria versions/ })).toContainText(
      'saved as version 2; nothing is evaluated again',
    );
    await expect(preview.locator('.switched-on')).toHaveCount(0);
    await expectAccessible(page, 'app-export-page');
    await preview.getByRole('button', { name: 'Import the configuration…' }).click();

    const question = page.getByRole('alertdialog', { name: 'Import the configuration?' });
    await expect(question).toContainText('its criteria become version 2;');
    await question.getByRole('button', { name: 'Import the configuration' }).click();

    await expect(page.locator('app-export-page .notice-ok')).toContainText(
      'Imported the configuration: the settings and',
    );
    expect(await criteriaVersion(request)).toBe(2);
  });

  test('names the site an import switches on before it does', async ({ page, request }) => {
    await choose(page, await configurationSwitchingOnJobsCh(page, request));

    const preview = page.locator('app-import-preview');
    await expect(preview.locator('.switched-on')).toHaveText(SWITCHES_ON_JOBS_CH);
    await preview.getByRole('button', { name: 'Import the configuration…' }).click();
    const question = page.getByRole('alertdialog', { name: 'Import the configuration?' });
    await expect(question).toContainText(SWITCHES_ON_JOBS_CH);
    await question.getByRole('button', { name: 'Import the configuration' }).click();

    await expect(page.locator('app-export-page .notice-ok')).toBeVisible();
    expect((await source(request, 'jobsch')).enabled).toBe(true);
  });

  test('replaces the database with the one it exported and loads the app anew', async ({
    page,
    request,
  }) => {
    const vacancies = (await (await request.get(`${SERVER}/api/vacancies?page=0`)).json()).total;
    await open(page);
    await choose(page, await download(page, 'Whole database', 'jobs-full.zip'));

    const preview = page.locator('app-import-preview');
    await expect(preview.getByRole('row', { name: /^Vacancies/ })).toBeVisible();
    await preview.getByRole('button', { name: 'Replace the database…' }).click();
    const question = page.getByRole('alertdialog', { name: 'Replace the whole database?' });
    await expect(question).toContainText('This cannot be undone.');
    const reloaded = page.waitForEvent('load');
    await question.getByRole('button', { name: 'Replace the database' }).click();

    await expect(page.locator('app-export-page .notice-ok')).toContainText(
      'The app reloads to show it…',
      { timeout: WHOLE_IMPORT_MS },
    );
    await reloaded;
    await expect(page.getByRole('heading', { name: 'Export / import' })).toBeVisible();
    await expect(page.locator('app-export-page .notice-ok')).toHaveCount(0);
    expect((await (await request.get(`${SERVER}/api/vacancies?page=0`)).json()).total).toBe(
      vacancies,
    );
  });

  test('says why a file is refused and changes nothing', async ({ page }) => {
    await open(page);
    await choose(page, {
      name: 'notes.zip',
      mimeType: 'application/zip',
      buffer: Buffer.from('not a zip'),
    });

    await expect(page.locator('app-export-page [role=alert]')).toContainText(
      'This file cannot be imported:',
    );
    await expect(page.locator('app-export-page [role=alert]')).toContainText(
      'Nothing was changed.',
    );
    await expect(page.locator('app-import-preview')).toHaveCount(0);
  });
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`export, ${look}`, () => {
    test.use(options);

    test('looks as agreed with the preview of a configuration', async ({ page, request }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await choose(page, await configurationSwitchingOnJobsCh(page, request));
      await expect(page.locator('app-import-preview .switched-on')).toBeVisible();

      await expect(page).toHaveScreenshot(`export-${look}.png`, {
        fullPage: look === 'phone',
        mask: [page.locator('app-import-preview .kind')],
      });
      await expectAccessible(page, 'app-export-page');
    });
  });
}
