import { type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectReadsInFull,
  FRIDAY_13_NOV_ZURICH,
  lowControls,
  scrollsSideways,
  speaking,
  test,
} from './fixtures';

/**
 * A source its pause kept from starting: the message after the start, "Start anyway" in it and the same words in the
 * list. The test answers the starts itself, so no source is asked for anything.
 */

const IN_SIX_HOURS = '2026-11-13T21:16:05+01:00';
const ON_SATURDAY = '2026-11-14T03:00:00+01:00';

const INTERVAL = {
  reason: 'interval',
  allowedFrom: IN_SIX_HOURS,
  minIntervalMinutes: 360,
  blockedInARow: null,
};
const BLOCKED = {
  reason: 'blocked',
  allowedFrom: ON_SATURDAY,
  minIntervalMinutes: 360,
  blockedInARow: 2,
};

const SERVER_WORDS = 'The previous run started less than 6 hours ago';

/** The question before a start anyway of LinkedIn, held by an interval of six hours. */
const HELD_BY_INTERVAL = {
  en: /LinkedIn is paused until 21:16: at least 6 hours must pass between two runs\./,
  ru: /LinkedIn на паузе до 21:16: между запусками должно пройти не меньше 6 часов\./,
  de: /LinkedIn pausiert bis 21:16: Der Mindestabstand zwischen zwei Läufen ist 6 Stunden\./,
} as const;

const NOTHING_STARTED = {
  en: 'Nothing was started.',
  ru: 'Ничего не запущено.',
  de: 'Es wurde nichts gestartet.',
} as const;

const ANYWAY = {
  en: 'Start anyway',
  ru: 'Всё равно запустить',
  de: 'Trotzdem starten',
} as const;

type Pause = typeof INTERVAL | typeof BLOCKED;

/** A run of a source: skipped for its pause, or going without one. */
function runOf(source: string, pause: Pause | null) {
  return {
    id: `run-${source}`,
    stage: 'collect',
    source,
    dryRun: false,
    launchId: 'launch-1',
    trigger: 'manual',
    status: pause ? 'failed' : 'ok',
    counters: {
      found: 0,
      new: 0,
      titleRejected: 0,
      saved: 0,
      fetched: 0,
      requests: 0,
      closed: 0,
      merged: 0,
      taken: 0,
      submitted: 0,
      rejected: null,
    },
    marks: pause ? ['skipped'] : [],
    errors: pause ? [SERVER_WORDS] : [],
    model: null,
    builtInRunId: null,
    builtIn: null,
    cvAdvice: null,
    cardCheck: null,
    pause,
    refusal: null,
    startedAt: FRIDAY_13_NOV_ZURICH.toISOString(),
    finishedAt: FRIDAY_13_NOV_ZURICH.toISOString(),
  };
}

type Run = ReturnType<typeof runOf>;

/**
 * Serves two enabled sources, paused from the first start on as if another tab had collected them meanwhile, and
 * answers that start with the runs given; the forced start of one source goes.
 */
async function pausedSources(page: Page, runs: readonly Run[]): Promise<unknown[]> {
  const asked: unknown[] = [];
  let shown: readonly Run[] = [];
  const pauses: Record<string, Pause> = { linkedin: INTERVAL, jobsch: BLOCKED };
  await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
  await page.route('**/api/sources', async (route) => {
    const response = await route.fetch();
    const sources = (await response.json()) as { id: string; limits: object }[];
    const json = sources.map((source) => {
      const pause = pauses[source.id];
      if (!pause) return { ...source, enabled: false };
      const ready = {
        ...source,
        enabled: true,
        adapter: true,
        requestsToday: 0,
        nextRunAt: null,
        limits: { ...source.limits, minIntervalMinutes: pause.minIntervalMinutes },
      };
      if (asked.length === 0) return ready;
      return {
        ...ready,
        nextRunAt: pause.allowedFrom,
        nextRunReason: pause.reason,
        blockedInARow: pause.blockedInARow,
      };
    });
    await route.fulfill({ response, json });
  });
  await page.route(
    (url) => url.pathname.startsWith('/api/runs'),
    (route) => {
      const request = route.request();
      const id = new URL(request.url()).pathname.split('/')[3];
      if (request.method() === 'POST') {
        const body = request.postDataJSON() as { source: string | null };
        asked.push(body);
        shown = body.source === null ? runs : [runOf(body.source, null)];
        return route.fulfill({ json: { runIds: shown.map((run) => run.id) } });
      }
      if (id) return route.fulfill({ json: shown.find((run) => run.id === id) });
      const { startedAt, finishedAt } = runOf('linkedin', null);
      const launch = {
        launchId: 'launch-1',
        trigger: 'manual',
        status: 'failed',
        dryRun: false,
        startedAt,
        finishedAt,
        runs: shown,
      };
      const items = shown.length > 0 ? [launch] : [];
      return route.fulfill({ json: { items, page: 0, size: 50, total: items.length } });
    },
  );
  return asked;
}

async function collect(page: Page): Promise<void> {
  await page.goto('/collect/runs');
  await page.locator('app-runs-page form button[type=submit]').click();
  await page.getByRole('alertdialog').locator('button.primary').click();
  await expect(message(page)).toBeVisible();
}

const message = (page: Page) => page.locator('app-runs-page .start-result');

const BOTH = [runOf('linkedin', INTERVAL), runOf('jobsch', BLOCKED)];

const LOOKS = [
  { width: 390, theme: 'light' },
  { width: 390, theme: 'dark' },
  { width: 1440, theme: 'light' },
] as const;

for (const { width, theme } of LOOKS) {
  test.describe(`A skipped source at ${width}px, ${theme}`, () => {
    test.use({
      colorScheme: theme,
      timezoneId: 'Europe/Zurich',
      viewport: { width, height: 844 },
    });

    for (const language of ['en', 'ru', 'de'] as const) {
      test(`says why and from when, with nothing cut, ${language}`, async ({ page }) => {
        await speaking(page, language);
        await pausedSources(page, BOTH);
        await collect(page);

        await expect(message(page).locator('p')).toHaveText(NOTHING_STARTED[language]);
        await expect(message(page).locator('li')).toHaveText([/LinkedIn.*21:16/, /jobs\.ch.*14.*/]);
        await expect(message(page).getByRole('button')).toHaveText([
          ANYWAY[language],
          ANYWAY[language],
        ]);
        await expect(page.locator('app-runs-page')).not.toContainText(SERVER_WORDS);
        for (const text of [
          ...(await message(page).locator('.why').all()),
          ...(await message(page).getByRole('button').all()),
          page.locator('app-run-list .sub').first(),
        ]) {
          await expectReadsInFull(text);
        }
        expect(await scrollsSideways(message(page))).toBe(false);
        expect(width === 390 ? await lowControls(message(page)) : []).toEqual([]);
        await expectAccessible(page, 'app-runs-page');
        if (width === 390) {
          await expect(message(page)).toHaveScreenshot(`skipped-source-${language}-${theme}.png`);
        }

        await message(page).getByRole('button').first().click();
        const question = page.getByRole('alertdialog');
        await expect(question).toContainText(HELD_BY_INTERVAL[language]);
        await expectReadsInFull(question);
        expect(await scrollsSideways(question)).toBe(false);
      });
    }
  });
}

test.describe('Start anyway', () => {
  test('is beside what started in a start of several sources', async ({ page }) => {
    await pausedSources(page, [runOf('linkedin', INTERVAL), runOf('jobsch', null)]);
    await collect(page);

    await expect(message(page).locator('p')).toHaveText('Collection started: 1 run, skipped: 1.');
    await expect(message(page).getByRole('button', { name: 'Start anyway' })).toHaveCount(1);
    await expectAccessible(page, 'app-runs-page');
  });

  test('says the blocks and the requests first, then starts that source alone', async ({
    page,
  }) => {
    const asked = await pausedSources(page, BOTH);
    await collect(page);
    await message(page).getByRole('button').nth(1).click();

    const question = page.getByRole('alertdialog', { name: /^Collect from jobs\.ch, up to \d+/ });
    await expect(question).toContainText('the site blocked the last 2 attempts.');
    await expectAccessible(page, 'app-confirm');
    await question.getByRole('button', { name: 'Start anyway' }).click();

    await expect(message(page)).toHaveText('Collection started: 1 run.');
    await expect(message(page)).toBeFocused();
    expect(asked).toEqual([
      { source: null, dryRun: false },
      { source: 'jobsch', dryRun: false, force: true },
    ]);
  });
});
