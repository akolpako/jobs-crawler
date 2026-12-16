import { type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, scrollsSideways, speaking, test } from './fixtures';

test.describe.configure({ mode: 'parallel' });

const ALREADY_RUNNING = {
  en: 'A collection is already running.',
  ru: 'Сбор уже идёт.',
  de: 'Es läuft bereits eine Sammlung.',
} as const;

const LONG_REFUSAL =
  'The collection was refused: the configuration of the source group north-west-region-collector-primary-instance-0001 ' +
  'names no search words and no location, and the schedule of that group is switched off until a person confirms it.';
const FOUR_HUNDRED_CHARACTERS = 'The configuration names no search words and no location. '
  .repeat(7)
  .trim();
const UNBREAKABLE_TOKEN = `Refused: https://example.com/${'a1b2c3d4e5'.repeat(18)}`;

type Language = keyof typeof ALREADY_RUNNING;
type Answer = { readonly status: number; readonly detail: string } | 'started';

/** Where the error of a start stands on a screen, which button starts the collection and which controls it must spare. */
interface Place {
  readonly error: string;
  readonly play: string;
  readonly controls: string;
  readonly applied: string;
  readonly axe: string;
}

const IN_STRIP: Place = {
  error: 'header.topbar .start-error .notice-warn',
  play: 'header.topbar li.stage[data-stage="collect"] button.run',
  controls: 'header.topbar li.stage a, header.topbar li.stage button',
  applied: 'header.topbar li.stage[data-stage="applied"] > a',
  axe: 'header.topbar',
};
const ON_DIGEST: Place = {
  error: 'app-digest-page .notice-warn.message',
  play: 'app-digest-page li.stage[data-stage="collect"] button.run',
  controls: 'app-digest-page .box.flow li.stage a, app-digest-page .box.flow li.stage button',
  applied: 'app-digest-page li.stage[data-stage="applied"] a.tile',
  axe: 'app-digest-page',
};
const SCREENS: Readonly<Record<string, Place>> = {
  '/review': IN_STRIP,
  '/evaluate': IN_STRIP,
  '/collect/runs': IN_STRIP,
  '/digest': ON_DIGEST,
};

/** Answers the starts of a collection (`/api/runs`) or of the built-in evaluation; the test changes the answer. */
async function answerStarts(
  page: Page,
  path: string,
  first: Answer,
): Promise<(answer: Answer) => void> {
  let answer = first;
  await enableASource(page);
  await page.route(
    (url) => url.pathname === path,
    (route) => {
      if (route.request().method() !== 'POST') return route.fallback();
      if (answer === 'started') return route.fulfill({ status: 200, json: { runId: 'run-1' } });
      const { status, detail } = answer;
      return route.fulfill({
        status,
        contentType: 'application/problem+json',
        body: JSON.stringify({ title: 'Refused', status, detail }),
      });
    },
  );
  return (next) => {
    answer = next;
  };
}

/** The sources of the test data are off, and a start that would ask none of them has no button to agree. */
async function enableASource(page: Page): Promise<void> {
  await page.route('**/api/sources', async (route) => {
    const response = await route.fetch();
    const [first, ...rest] = await response.json();
    await route.fulfill({ response, json: [{ ...first, enabled: true, adapter: true }, ...rest] });
  });
}

/** The Collect stage is offered a failed built-in evaluation to run again: a problem row with a fix button. */
async function showFailedEvaluation(page: Page): Promise<void> {
  await page.route('**/api/pipeline', async (route) => {
    const response = await route.fetch();
    const pipeline = await response.json();
    pipeline.attention = [
      ...pipeline.attention,
      { kind: 'evaluation_failed', reason: 'rate_limited', error: null },
    ];
    await route.fulfill({ response, json: pipeline });
  });
}

/** The play button of Collect, pressed and agreed; the answer of the server is the test's. */
async function startCollection(page: Page, place: Place): Promise<void> {
  await page.locator(place.play).click();
  await agree(page);
}

async function agree(page: Page): Promise<void> {
  const question = page.getByRole('alertdialog');
  await expect(question).toBeVisible();
  await question.locator('button.primary').click();
}

/** The whole text is on the screen, inside it, and nothing stands over it. */
async function expectReadable(page: Page, error: Locator, text: string): Promise<void> {
  await expect(error).toHaveText(text);
  const width = page.viewportSize()!.width;
  const box = (await error.boundingBox())!;
  expect(box.x).toBeGreaterThanOrEqual(0);
  expect(box.x + box.width).toBeLessThanOrEqual(width);
  expect(await error.evaluate((element) => element.scrollHeight - element.clientHeight)).toBe(0);
  expect(await error.evaluate((element) => element.scrollWidth - element.clientWidth)).toBe(0);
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
}

/** Below the strip the sheet starts under the error, not under its first line. */
async function expectSheetBelow(page: Page, error: Locator): Promise<void> {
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

/** Every stage link and button is inside the screen, touches the error nowhere and is what a click at its middle hits. */
async function expectControlsFree(page: Page, place: Place): Promise<void> {
  const trouble = await page.evaluate(({ error, controls }) => {
    const errorBox = document.querySelector(error)!.getBoundingClientRect();
    const found = [...document.querySelectorAll(controls)].filter((control) => {
      const box = control.getBoundingClientRect();
      return box.width > 1 && box.height > 1;
    });
    const problems = found.flatMap((control) => {
      const box = control.getBoundingClientRect();
      const label = `${control.tagName} ${control.getAttribute('aria-label') ?? control.textContent?.trim()}`;
      const hit = document.elementFromPoint(box.left + box.width / 2, box.top + box.height / 2);
      return [
        ...(box.left < 0 || box.right > window.innerWidth ? [`${label} leaves the screen`] : []),
        ...(box.left < errorBox.right - 0.5 &&
        box.right > errorBox.left + 0.5 &&
        box.top < errorBox.bottom - 0.5 &&
        box.bottom > errorBox.top + 0.5
          ? [`${label} meets the error`]
          : []),
        ...(hit && control.contains(hit) ? [] : [`${label} is covered`]),
      ];
    });
    return found.length === 0 ? ['no control found'] : problems;
  }, place);
  expect(trouble).toEqual([]);
}

/** The error is read in full and spares every control; the page does not scroll sideways. */
async function expectClear(
  page: Page,
  place: Place,
  text: string,
  options: { readonly below: boolean },
): Promise<void> {
  const error = page.locator(place.error);
  await expectReadable(page, error, text);
  if (options.below) await expectSheetBelow(page, error);
  await expectControlsFree(page, place);
}

function heightOf(page: Page, selector: string): Promise<number> {
  return page.locator(selector).evaluate((element) => element.getBoundingClientRect().height);
}

/** Play and a link of the strip answer a real click after the error: the question opens, a stage screen follows. */
async function expectClickable(page: Page, place: Place): Promise<void> {
  await page.locator(place.play).click();
  const question = page.getByRole('alertdialog');
  await expect(question).toBeVisible();
  await question.getByRole('button').first().click();
  await expect(question).toHaveCount(0);
  await page.locator(place.applied).click();
  await expect(page).toHaveURL(/\/applied$/);
}

const ALL_SCREENS = Object.keys(SCREENS);
const STRIP_AND_DIGEST = ['/review', '/digest'] as const;

interface Look {
  readonly width: number;
  readonly theme: 'light' | 'dark';
  readonly language: Language;
  readonly screens: readonly string[];
}

const WIDTH_LOOKS: readonly Look[] = [
  { width: 360, theme: 'light', language: 'en', screens: ALL_SCREENS },
  { width: 360, theme: 'dark', language: 'ru', screens: STRIP_AND_DIGEST },
  { width: 360, theme: 'light', language: 'de', screens: STRIP_AND_DIGEST },
  { width: 1280, theme: 'light', language: 'en', screens: ALL_SCREENS },
  { width: 1280, theme: 'light', language: 'ru', screens: STRIP_AND_DIGEST },
  { width: 1280, theme: 'dark', language: 'de', screens: STRIP_AND_DIGEST },
  { width: 899, theme: 'light', language: 'en', screens: STRIP_AND_DIGEST },
  { width: 900, theme: 'dark', language: 'en', screens: STRIP_AND_DIGEST },
  { width: 901, theme: 'light', language: 'en', screens: STRIP_AND_DIGEST },
  { width: 1440, theme: 'light', language: 'en', screens: ['/digest'] },
];

for (const { width, theme, language, screens } of WIDTH_LOOKS) {
  test.describe(`The error of a start at ${width}px, ${theme}, ${language}`, () => {
    test.use({ colorScheme: theme, viewport: { width, height: 844 } });

    for (const screen of screens) {
      const place = SCREENS[screen];
      test(`is read in full on ${screen}`, async ({ page }) => {
        await speaking(page, language);
        await page.goto(screen);
        const below = place === IN_STRIP;
        const answer = await answerStarts(page, '/api/runs', {
          status: 409,
          detail: 'Collecting.',
        });
        await page.locator(place.play).waitFor();
        const restHeight = await heightOf(page, place.axe);

        await startCollection(page, place);
        await expectClear(page, place, ALREADY_RUNNING[language], { below });

        answer({ status: 400, detail: LONG_REFUSAL });
        await startCollection(page, place);
        await expectClear(page, place, LONG_REFUSAL, { below });

        answer({ status: 422, detail: FOUR_HUNDRED_CHARACTERS });
        await startCollection(page, place);
        await expectClear(page, place, FOUR_HUNDRED_CHARACTERS, { below });

        answer({ status: 422, detail: UNBREAKABLE_TOKEN });
        await startCollection(page, place);
        await expectClear(page, place, UNBREAKABLE_TOKEN, { below });
        await expectAccessible(page, place.axe);
        await expectClickable(page, place);

        await page.goto(screen);
        await page.locator(place.play).waitFor();
        answer('started');
        await startCollection(page, place);
        await expect(page.locator(place.error)).toHaveCount(0);
        await expect.poll(() => heightOf(page, place.axe)).toBe(restHeight);
      });
    }
  });
}

const SCROLLING_WIDTHS = [900, 1024, 1179] as const;

for (const width of SCROLLING_WIDTHS) {
  test.describe(`The error of a start from a scrolled page at ${width}px`, () => {
    test.use({ viewport: { width, height: 844 } });

    test('stays in view with the strip', async ({ page }) => {
      await answerStarts(page, '/api/runs', { status: 400, detail: LONG_REFUSAL });
      await page.goto('/collect/runs');
      await page.locator(IN_STRIP.play).waitFor();
      await page.locator('main#main').evaluate((main) => {
        main.style.paddingBottom = '3000px';
      });
      await page.evaluate(() => window.scrollTo(0, 400));
      expect(await page.evaluate(() => window.scrollY)).toBeGreaterThan(0);

      await startCollection(page, IN_STRIP);

      const error = page.locator(IN_STRIP.error);
      await expectReadable(page, error, LONG_REFUSAL);
      await expect(error).toBeInViewport({ ratio: 1 });
      await expect(page.locator(IN_STRIP.play)).toBeInViewport({ ratio: 1 });
      await expectControlsFree(page, IN_STRIP);
    });
  });
}

const FIX_LOOKS = [
  { width: 390, language: 'de' },
  { width: 1024, language: 'ru' },
] as const;

for (const { width, language } of FIX_LOOKS) {
  test.describe(`The error of a start from a problem row at ${width}px, ${language}`, () => {
    test.use({ viewport: { width, height: 844 } });

    for (const [screen, place, fix] of [
      ['/evaluate', IN_STRIP, 'app-stage-problems button.btn'],
      ['/digest', ON_DIGEST, 'app-digest-page app-attention li button.btn'],
    ] as const) {
      test(`is read in full on ${screen}`, async ({ page }) => {
        await speaking(page, language);
        await showFailedEvaluation(page);
        const answer = await answerStarts(page, '/api/evaluation/runs', {
          status: 400,
          detail: FOUR_HUNDRED_CHARACTERS,
        });
        await page.goto(screen);

        await page.locator(fix).click();
        await agree(page);
        await expectClear(page, place, FOUR_HUNDRED_CHARACTERS, { below: place === IN_STRIP });

        answer({ status: 422, detail: UNBREAKABLE_TOKEN });
        await page.locator(fix).click();
        await agree(page);
        await expectClear(page, place, UNBREAKABLE_TOKEN, { below: place === IN_STRIP });
        await expectAccessible(page, place.axe);
      });
    }
  });
}

test.describe('The errors of two stages', () => {
  test.use({ viewport: { width: 1280, height: 844 } });

  test('show only the last one, in the same row', async ({ page }) => {
    await showFailedEvaluation(page);
    await answerStarts(page, '/api/runs', { status: 400, detail: LONG_REFUSAL });
    await answerStarts(page, '/api/evaluation/runs', { status: 422, detail: UNBREAKABLE_TOKEN });
    await page.goto('/evaluate');

    await startCollection(page, IN_STRIP);
    await expectClear(page, IN_STRIP, LONG_REFUSAL, { below: true });
    await page.locator('app-stage-problems button.btn').click();
    await agree(page);

    await expect(page.locator('header.topbar .notice-warn')).toHaveCount(1);
    await expectClear(page, IN_STRIP, UNBREAKABLE_TOKEN, { below: true });
  });
});
