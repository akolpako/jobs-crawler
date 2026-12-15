import { type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, scrollsSideways, speaking, test } from './fixtures';

const ALREADY_RUNNING = {
  en: 'A collection is already running.',
  ru: 'Сбор уже идёт.',
  de: 'Es läuft bereits eine Sammlung.',
} as const;

const LONG_REFUSAL =
  'The collection was refused: the configuration of the source group north-west-region-collector-primary-instance-0001 ' +
  'names no search words and no location, and the schedule of that group is switched off until a person confirms it.';

const SCREENS = ['/review', '/evaluate', '/collect/runs'] as const;
const WIDTHS = [390, 360] as const;
const LANGUAGES = ['en', 'ru', 'de'] as const;

/** The play button of Collect in the strip, pressed and agreed; the answer of the server is the test's. */
async function startCollection(page: Page): Promise<void> {
  await page.locator('header.topbar li.stage[data-stage="collect"] button.run').click();
  const question = page.getByRole('alertdialog');
  await expect(question).toBeVisible();
  await question.locator('button.primary').click();
}

function refuseStarts(page: Page, status: number, detail: string): Promise<void> {
  return page.route(
    (url) => url.pathname === '/api/runs',
    (route) =>
      route.request().method() === 'POST'
        ? route.fulfill({
            status,
            contentType: 'application/problem+json',
            body: JSON.stringify({ title: 'Refused', status, detail }),
          })
        : route.fallback(),
  );
}

/** The whole text is on the screen, inside it, and nothing stands over it or below it but the screen itself. */
async function expectReadable(page: Page, error: Locator, text: string): Promise<void> {
  await expect(error).toHaveText(text);
  const width = page.viewportSize()!.width;
  const box = (await error.boundingBox())!;
  expect(box.x).toBeGreaterThanOrEqual(0);
  expect(box.x + box.width).toBeLessThanOrEqual(width);
  expect(await error.evaluate((element) => element.scrollHeight - element.clientHeight)).toBe(0);
  expect(await scrollsSideways(error)).toBe(false);
  const covered = await error.evaluate((element) => {
    const box = element.getBoundingClientRect();
    const points = [
      [box.left + 4, box.top + 4],
      [box.left + box.width / 2, box.top + box.height / 2],
      [box.right - 4, box.bottom - 4],
    ];
    return points.filter(([x, y]) => !element.contains(document.elementFromPoint(x, y))).length;
  });
  expect(covered).toBe(0);
  await expect
    .poll(() =>
      error.evaluate(
        (element) =>
          document.querySelector('main#main')!.getBoundingClientRect().top -
          element.getBoundingClientRect().bottom,
      ),
    )
    .toBeGreaterThanOrEqual(-0.5);
}

for (const width of WIDTHS) {
  for (const theme of ['light', 'dark'] as const) {
    for (const language of LANGUAGES) {
      test.describe(`The error of a start at ${width}px, ${theme}, ${language}`, () => {
        test.use({ colorScheme: theme, viewport: { width, height: 844 } });

        for (const screen of SCREENS) {
          test(`is read in full on ${screen}`, async ({ page }) => {
            await speaking(page, language);
            await page.goto(screen);
            const error = page.locator('header.topbar .start-error .notice-warn');

            await refuseStarts(page, 409, 'Collecting.');
            await startCollection(page);
            await expectReadable(page, error, ALREADY_RUNNING[language]);

            await page.unroute((url) => url.pathname === '/api/runs');
            await refuseStarts(page, 400, LONG_REFUSAL);
            await startCollection(page);
            await expectReadable(page, error, LONG_REFUSAL);
            await expectAccessible(page, 'header.topbar');
          });
        }
      });
    }
  }
}
