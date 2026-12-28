import { type APIRequestContext, type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  expectReadsInFull,
  expectStructure,
  layoutShifts,
  SERVER,
  shiftScore,
  test,
} from './fixtures';

/**
 * Onboarding on a database without settings, sources and criteria, as on a new installation (`/e2e/reset-empty`).
 * The next test's reset brings the data of `E2eData` back.
 */

async function emptyDatabase(request: APIRequestContext): Promise<void> {
  const response = await request.post(`${SERVER}/e2e/reset-empty`);
  expect(response.status()).toBe(204);
}

async function open(page: Page): Promise<void> {
  await page.goto('/');
  await expect(page).toHaveURL(/\/onboarding$/);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
}

/** What the browser shows in red: console errors, uncaught errors and answers of 400 and up, as they come. */
function failures(page: Page): string[] {
  const seen: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') seen.push(message.text());
  });
  page.on('pageerror', (error) => seen.push(error.message));
  page.on('response', (response) => {
    if (response.status() >= 400) seen.push(`${response.status()} ${response.url()}`);
  });
  return seen;
}

const NAMES = [
  'Language',
  'Country',
  'Search words',
  'Title filter',
  'Hard rules',
  'Pluses and minuses',
  'Sources',
  'Evaluation',
  'Prepare and CV',
  'How it works',
];

/** "Next" by the keyboard, then the live region names page `to`. */
async function nextByKeyboard(page: Page, to: number): Promise<void> {
  await page.getByRole('button', { name: 'Next' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.locator('.sr[aria-live=polite]')).toHaveText(
    `Step ${to} of 10: ${NAMES[to - 1]}`,
  );
}

/** Pages 1 to `to` - 1 as proposed; page `to` open. */
async function walkTo(page: Page, to: number): Promise<void> {
  for (let at = 1; at < to; at++) {
    await page.getByRole('button', { name: 'Next' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  }
}

/** Pages `from` to `to` - 1 as they stand; page `to` open. */
async function walkFrom(
  page: Page,
  from: number,
  to: number,
  words = { next: 'Next' },
): Promise<void> {
  for (let at = from; at < to; at++) {
    await page.getByRole('button', { name: words.next }).click();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  }
}

/** The configuration of `E2eData`, exported while the database still has it. */
async function exportedConfiguration(request: APIRequestContext) {
  const answer = await request.get(`${SERVER}/api/export?scope=config`);
  expect(answer.status()).toBe(200);
  return { name: 'jobs-config.zip', mimeType: 'application/zip', buffer: await answer.body() };
}

/** The key every model of the provider of the end-to-end server takes. */
const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
const ON_SKILL = 'Run /jobs evaluate in Claude Code';

function evaluateTile(page: Page) {
  return page.locator('app-digest-page li.stage[data-stage="evaluate"]');
}

/** The words of the other two languages that the way through Onboarding and into the app reads. */
const OTHER_LANGUAGES = [
  {
    language: 'ru',
    radio: /Русский/,
    next: 'Дальше',
    open: 'Открыть приложение',
    digest: 'Сводка',
    companies: 'Компании',
    skip: 'К содержимому',
  },
  {
    language: 'de',
    radio: /Deutsch/,
    next: 'Weiter',
    open: 'App öffnen',
    digest: 'Übersicht',
    companies: 'Firmen',
    skip: 'Zum Inhalt springen',
  },
];

test.describe('Onboarding', () => {
  test('a database with settings opens the app, not Onboarding', async ({ page }) => {
    await page.goto('/onboarding');

    await expect(page).toHaveURL(/\/digest$/);
  });

  test('the first opening of a clean database fails no request and logs no error', async ({
    page,
    request,
  }) => {
    await emptyDatabase(request);
    const seen = failures(page);

    await open(page);
    await page.waitForLoadState('networkidle');

    expect(seen).toEqual([]);
  });

  test('pages 1 and 2 with the keyboard, and the draft after a reload', async ({
    page,
    request,
  }) => {
    await emptyDatabase(request);
    await open(page);
    await expect(page).toHaveTitle('Getting started · jobs-crawler');
    await expect(page.locator('app-rail')).toHaveCount(0);

    await page.getByRole('radio', { name: /English/ }).focus();
    await page.keyboard.press('ArrowRight');
    await expect(page.getByRole('radio', { name: /Deutsch/ })).toBeChecked();
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(/Willkommen bei jobs-crawler/);
    await expect(page.locator('html')).toHaveAttribute('lang', 'de');

    await page.getByRole('button', { name: 'Weiter' }).focus();
    await page.keyboard.press('Enter');
    const country = page.getByRole('heading', { level: 1, name: 'Wo suchen Sie Arbeit?' });
    await expect(country).toBeFocused();
    await expect(page.getByRole('button', { name: /Schweiz/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.locator('[aria-live=polite]').last()).toHaveText('Schritt 2 von 10: Land');

    await page.reload();
    await expect(country).toBeVisible();
    await expect(page.getByRole('status')).toContainText(
      'Es geht dort weiter, wo Sie aufgehört haben',
    );

    await page.getByRole('button', { name: 'Zurück' }).focus();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('radio', { name: /Deutsch/ })).toBeChecked();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  });

  test('imports a configuration from page 1 and opens Digest', async ({ page, request }) => {
    const archive = await exportedConfiguration(request);
    await emptyDatabase(request);
    const seen = failures(page);
    await open(page);

    await page.locator('#import input[type=file]').setInputFiles(archive);
    const preview = page.locator('app-import-preview');
    await expect(preview.locator('.kind')).toContainText('Configuration');
    await expectAccessible(page, 'app-onboarding-page');
    await preview.getByRole('button', { name: 'Import the configuration…' }).click();
    await page
      .getByRole('alertdialog', { name: 'Import the configuration?' })
      .getByRole('button', { name: 'Import the configuration' })
      .click();

    await expect(page).toHaveURL(/\/digest$/);
    await expect(page.locator('app-rail')).toBeVisible();
    expect((await request.get(`${SERVER}/api/onboarding`).then((r) => r.json())).needed).toBe(
      false,
    );
    expect(
      await page.evaluate(() => localStorage.getItem('jobs-crawler.onboarding.v2')),
    ).toBeNull();
    await page.waitForLoadState('networkidle');
    expect(seen).toEqual([]);
  });

  test('the whole way from page 1 to Digest with the keyboard', async ({ page, request }) => {
    await emptyDatabase(request);
    const seen = failures(page);
    await open(page);

    for (let at = 1; at <= 9; at++) {
      if (at === 8) {
        await expect(page.getByRole('link', { name: 'Install the skill' })).toHaveAttribute(
          'href',
          'https://github.com/akolpako/jobs-crawler#the-jobs-skill',
        );
      }
      if (at === 5) {
        await page.reload();
        await expect(page.getByRole('status')).toContainText('Picking up where you left off');
      }
      await nextByKeyboard(page, at + 1);
    }
    await expect(page.locator('app-summary-step app-load-problem').first()).toContainText(
      'A collection will find nothing: no source is on.',
    );
    await page.getByRole('button', { name: 'Open the app' }).focus();
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/digest$/);
    await expect(page.locator('app-digest-page')).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    expect((await request.get(`${SERVER}/api/settings`)).status()).toBe(200);
    const criteria = await (await request.get(`${SERVER}/api/criteria`)).json();
    expect(criteria.hardRules).toContainEqual(
      expect.objectContaining({ key: 'country', countries: ['CH'] }),
    );
    expect(
      await page.evaluate(() => localStorage.getItem('jobs-crawler.onboarding.v2')),
    ).toBeNull();
    await page.waitForLoadState('networkidle');
    expect(seen).toEqual([]);
  });

  for (const words of OTHER_LANGUAGES) {
    test(`opens the app in ${words.language} at once, without a reload`, async ({
      page,
      request,
    }) => {
      await emptyDatabase(request);
      await open(page);
      await page.evaluate(() => document.body.setAttribute('data-first-load', ''));
      await page.locator('app-language-step .lang', { hasText: words.radio }).click();
      await expect(page.locator('html')).toHaveAttribute('lang', words.language);
      await walkFrom(page, 1, 10, words);

      await page.getByRole('button', { name: words.open }).click();

      await expect(page.getByRole('heading', { level: 1, name: words.digest })).toBeVisible();
      await expect(page).toHaveTitle(`${words.digest} · jobs-crawler`);
      await expect(page.locator('html')).toHaveAttribute('lang', words.language);
      await expect(page.locator('.skip-link')).toHaveText(words.skip);
      await page.locator('app-rail').getByRole('link', { name: words.companies }).click();
      await expect(page).toHaveTitle(`${words.companies} · jobs-crawler`);
      await expect(page.locator('html')).toHaveAttribute('lang', words.language);
      await expect(page.locator('body')).toHaveAttribute('data-first-load');
    });
  }

  test('an imported configuration opens Digest in the language of the archive', async ({
    page,
    request,
  }) => {
    const settings = await request.get(`${SERVER}/api/settings`).then((r) => r.json());
    const saved = await request.put(`${SERVER}/api/settings`, {
      data: { ...settings, language: 'ru' },
    });
    expect(saved.status()).toBe(200);
    const archive = await exportedConfiguration(request);
    await emptyDatabase(request);
    await open(page);

    await page.locator('#import input[type=file]').setInputFiles(archive);
    await page
      .locator('app-import-preview')
      .getByRole('button', { name: 'Import the configuration…' })
      .click();
    await page
      .getByRole('alertdialog', { name: 'Import the configuration?' })
      .getByRole('button', { name: 'Import the configuration' })
      .click();

    await expect(page.getByRole('heading', { level: 1, name: 'Сводка' })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ru');
  });

  test('only Spain: page 7 shows no Swiss site, and the write sends Spain alone', async ({
    page,
    request,
  }) => {
    await emptyDatabase(request);
    await open(page);
    await walkTo(page, 2);
    await page.getByRole('button', { name: /Spain/ }).click();
    await page.getByRole('button', { name: /Switzerland/ }).click();
    await expect(page.getByRole('button', { name: /Spain/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.getByRole('button', { name: /Switzerland/ })).toHaveAttribute(
      'aria-pressed',
      'false',
    );
    await walkFrom(page, 2, 7);

    const sites = page.locator('app-sites-step .src');
    await expect(sites.first()).toBeVisible();
    const names = await sites.locator('b').allTextContents();
    expect(names).toContain('LinkedIn');
    expect(names).toContain('Tecnoempleo');
    expect(names).not.toContain('jobs.ch');
    expect(names).not.toContain('swissdevjobs');
    const linkedIn = sites.filter({ hasText: 'LinkedIn' });
    await expect(linkedIn.locator('.reach')).toHaveText('Worldwide: will search in Spain');
    await expectAccessible(page, 'app-onboarding-page');

    await walkFrom(page, 7, 10);
    const write = page.waitForRequest(
      (r) => r.method() === 'POST' && r.url().endsWith('/api/onboarding'),
    );
    await page.getByRole('button', { name: 'Open the app' }).click();
    const body = (await write).postDataJSON();
    expect(body.countries).toEqual(['ES']);
    expect(body.criteria.hardRules).toContainEqual(
      expect.objectContaining({ key: 'country', countries: ['ES'] }),
    );
    const ids = body.sources.map((s: { id: string }) => s.id);
    expect(ids).toContain('linkedin');
    expect(ids).not.toContain('jobsch');
    expect(ids).not.toContain('swissdevjobs');
    await expect(page).toHaveURL(/\/digest$/);
  });

  test('page 7 links the terms of every site that declares them; pages 8 and 10 as checked', async ({
    page,
    request,
  }) => {
    await emptyDatabase(request);
    await open(page);
    await walkTo(page, 7);

    const terms = page.getByRole('link', { name: 'Terms of examplejobs site' });
    await expect(terms).toHaveAttribute('href', 'https://www.example.com/terms');
    await expect(terms).toHaveAttribute('target', '_blank');
    await expect(terms).toHaveAttribute('rel', 'noopener');
    await expect(page.getByRole('link', { name: 'Terms of jobs.ch' })).toHaveAttribute(
      'href',
      'https://www.jobs.ch/en/terms/',
    );
    await expect(page.getByRole('link', { name: 'Terms of LinkedIn' })).toHaveAttribute(
      'href',
      'https://www.linkedin.com/legal/user-agreement',
    );
    await expect(page.getByRole('link', { name: 'Terms of swissdevjobs' })).toHaveAttribute(
      'href',
      'https://static.swissdevjobs.ch/documents/Terms-And-Conditions-2026-current.pdf',
    );
    await expect(page.locator('app-sites-step a.terms')).toHaveCount(4);
    await expect(page.locator('app-sites-step .src', { hasText: 'Tecnoempleo' })).toHaveCount(0);
    expect((await terms.boundingBox())!.height).toBeGreaterThanOrEqual(32);

    await page.getByRole('button', { name: 'Next' }).click();
    await expect(page.locator('app-evaluate-step .con')).toHaveCSS(
      'font-family',
      '"Atkinson Hyperlegible Mono", Menlo, Consolas, ui-monospace, monospace',
    );

    await page.getByRole('button', { name: 'Next' }).click();
    await page.getByRole('button', { name: 'Next' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
    await expect(page.locator('app-summary-step app-load-problem button').first()).toHaveText(
      'Switch on sources',
    );
  });

  test('built in with a key, play on Digest runs the evaluation', async ({ page, request }) => {
    await emptyDatabase(request);
    await open(page);
    await walkTo(page, 8);
    await page.locator('app-evaluate-step .mode label', { hasText: 'Built-in evaluation' }).click();
    await page.getByRole('button', { name: 'Set up: Anthropic' }).click();
    await page.getByRole('dialog').locator('input').fill(KEY);
    await page.getByRole('button', { name: 'Save key' }).click();
    await expect(page.locator('app-evaluate-step [role=status]').last()).toContainText('accepted');
    await walkFrom(page, 8, 10);
    await page.getByRole('button', { name: 'Open the app' }).click();
    await expect(page).toHaveURL(/\/digest$/);
    await expect(
      evaluateTile(page).getByRole('button', {
        name: 'Nothing to evaluate: the queues are empty',
      }),
    ).toBeVisible();
    expect((await request.post(`${SERVER}/e2e/filter-batch`)).ok()).toBe(true);
    await page.reload();

    const tile = evaluateTile(page);
    await tile.getByRole('button', { name: 'Start the built-in evaluation' }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: 'Evaluate' }).click();

    await expect(tile.locator('a.tile')).toHaveAttribute(
      'aria-description',
      /^Evaluate: built-in run done \d{2}:\d{2}: \d+ vacanc(y|ies) evaluated/,
      { timeout: 20_000 },
    );
  });

  test('with the agent play is grey and names /jobs', async ({ page, request }) => {
    await emptyDatabase(request);
    await open(page);
    await walkFrom(page, 1, 10);
    await page.getByRole('button', { name: 'Open the app' }).click();
    await expect(page).toHaveURL(/\/digest$/);

    const play = evaluateTile(page).getByRole('button', { name: ON_SKILL });
    await expect(play).toHaveAttribute('aria-disabled', 'true');
  });

  test('the agent console plays without moving anything around it', async ({ page, request }) => {
    await emptyDatabase(request);
    await open(page);
    await walkTo(page, 8);
    const agentConsole = page.locator('app-agent-console');
    await expect(agentConsole.locator('p.wait')).not.toHaveCount(0);
    // The page still slides in: its boxes are read once it has come to rest.
    await page
      .locator('app-onboarding-page .page')
      .evaluate((slid) => Promise.all(slid.getAnimations().map((a) => a.finished)));
    await page.evaluate(() => {
      const boxes = new Map<Element, string>();
      const inside = document.querySelector('app-agent-console')!;
      for (const el of document.querySelectorAll('body *')) {
        if (inside.contains(el) && el !== inside) continue;
        boxes.set(el, JSON.stringify(el.getBoundingClientRect()));
      }
      (window as unknown as { boxes: typeof boxes }).boxes = boxes;
    });
    await expect(agentConsole.locator('p.wait')).toHaveCount(0, { timeout: 5000 });
    const moved = await page.evaluate(() => {
      const boxes = (window as unknown as { boxes: Map<Element, string> }).boxes;
      const out: string[] = [];
      boxes.forEach((before, el) => {
        if (JSON.stringify(el.getBoundingClientRect()) !== before) {
          out.push(`${el.tagName.toLowerCase()}.${el.className}`);
        }
      });
      return out;
    });
    expect(moved).toEqual([]);
    await expect(agentConsole.locator('p')).toHaveText([
      '› /jobs evaluate',
      'evaluation_next_batch · 12 vacancies',
      'evaluation_submit_rating · green 3',
      'Done: 3 in Review',
      '› /jobs prepare',
      'cv_fit_get · Senior Java Engineer',
      'Done: the CV checked against the vacancy',
    ]);
  });
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Onboarding, ${look}`, () => {
    test.use({ ...options, reducedMotion: 'reduce' });

    test('pages 1 and 2 look as agreed and pass axe', async ({ page, request }) => {
      await emptyDatabase(request);
      await open(page);
      await expectAccessible(page, 'app-onboarding-page');
      await expect(page).toHaveScreenshot(`onboarding-1-${look}.png`, { fullPage: true });
      if (look === 'light') {
        await expectStructure(page.locator('app-onboarding-page'), 'onboarding-language.aria.yml');
      }

      await page.getByRole('button', { name: 'Next' }).click();
      await expect(
        page.getByRole('heading', { level: 1, name: 'Where are you looking for work?' }),
      ).toBeFocused();
      await expectAccessible(page, 'app-onboarding-page');
      await expect(page).toHaveScreenshot(`onboarding-2-${look}.png`, { fullPage: true });
    });

    test('pages 7 to 10 look as agreed and pass axe', async ({ page, request }) => {
      await emptyDatabase(request);
      await open(page);
      await walkTo(page, 7);
      await expect(page.locator('app-sites-step .src').first()).toBeVisible();
      for (const at of [7, 8, 9, 10]) {
        await expectAccessible(page, 'app-onboarding-page');
        await expect(page).toHaveScreenshot(`onboarding-${at}-${look}.png`, { fullPage: true });
        if (at < 10) await page.getByRole('button', { name: 'Next' }).click();
        await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
      }
    });
  });
}

const SPOKEN = {
  en: { language: 'English', next: 'Next', builtin: 'Built-in evaluation' },
  ru: { language: 'Русский', next: 'Дальше', builtin: 'Встроенная оценка' },
  de: { language: 'Deutsch', next: 'Weiter', builtin: 'Eingebaute Bewertung' },
} as const;

const OPENAI_KEY = 'sk-proj-e2e-invented-000000-Mw4p';

/** The pages that read from the server as they open; page 8 and 10 with the built-in evaluation read the key. */
const READING = [2, 3, 7, 8, 10];

/** What a finger presses that is under 40px tall, and a control whose words do not fit it. */
function smallOrCut(page: Page): Promise<string[]> {
  return page.locator('app-onboarding-page').evaluate((root) =>
    [
      ...root.querySelectorAll<HTMLElement>(
        'button, a[href], input:not([type=radio]):not([type=checkbox]), textarea, summary, label.switch',
      ),
    ]
      .filter((el) => el.getClientRects().length > 0 && el.getBoundingClientRect().width > 1)
      .filter((el) => !el.closest('.sr, .rail, .top'))
      .flatMap((el) => {
        const name = `${el.tagName.toLowerCase()}.${[...el.classList].join('.')} ${el.textContent?.trim().slice(0, 24) ?? ''}`;
        const out: string[] = [];
        if (el.getBoundingClientRect().height < 40) out.push(`small: ${name}`);
        if (el.tagName === 'BUTTON' && el.scrollWidth > el.clientWidth) out.push(`cut: ${name}`);
        return out;
      }),
  );
}

/** Words past the five a row names, the first of them far wider than a phone. */
const MANY_WORDS = [
  'Softwarearchitekturverantwortungsbereichsleitungsfunktion',
  'kotlin',
  'scala',
  'golang',
  'rust',
  'python',
];

/** The rows of the summary whose "Change" left the top right corner of its row. */
function misplacedChange(page: Page): Promise<string[]> {
  return page.locator('app-summary-step .sum li').evaluateAll((rows) =>
    rows
      .filter((row) => {
        const box = row.getBoundingClientRect();
        const value = row.querySelector('span')!.getBoundingClientRect();
        const link = row.querySelector('a')!.getBoundingClientRect();
        return Math.abs(link.right - box.right) > 1 || Math.abs(link.top - value.top) > 1;
      })
      .map((row) => row.textContent!.trim()),
  );
}

test.describe('Onboarding on a phone', () => {
  test.use({ ...LOOKS.phone, reducedMotion: 'reduce' });

  for (const [language, spoken] of Object.entries(SPOKEN)) {
    test(`moves nothing once its reads answer and fits the width, ${language}`, async ({
      page,
      request,
    }) => {
      await emptyDatabase(request);
      await open(page);
      await page.locator('app-language-step label', { hasText: spoken.language }).click();
      const next = page.getByRole('button', { name: spoken.next, exact: true });
      for (let at = 1; at < 10; at++) {
        if (at === 8) {
          await page.locator('app-evaluate-step .mode label', { hasText: spoken.builtin }).click();
        }
        await next.click();
        await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
      }
      for (const at of READING) {
        await page.locator('.rail .cap').click();
        await page
          .locator('.rail li')
          .nth(at - 1)
          .locator('a, span.step')
          .first()
          .click();
        await page.reload();
        await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
        const shifts = await layoutShifts(page);
        expect(shiftScore(shifts), `page ${at}: ${shifts.join('\n')}`).toBeLessThan(0.005);
        expect(
          await page.evaluate(
            () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
          ),
          `page ${at}`,
        ).toBe(0);
        expect(await smallOrCut(page), `page ${at}`).toEqual([]);
      }
    });
  }

  for (const [language, spoken] of Object.entries(SPOKEN)) {
    test(`puts the long button of a lack of page 10 under its text, ${language}`, async ({
      page,
      request,
    }) => {
      await emptyDatabase(request);
      const data = { key: OPENAI_KEY };
      expect((await request.put(`${SERVER}/api/model/providers/openai`, { data })).ok()).toBe(true);
      await open(page);
      await page.locator('app-language-step label', { hasText: spoken.language }).click();
      await walkFrom(page, 1, 8, { next: spoken.next });
      await page.locator('app-evaluate-step .mode label', { hasText: spoken.builtin }).click();
      await walkFrom(page, 8, 10, { next: spoken.next });

      const lack = page.locator('app-summary-step .lacks app-load-problem.stacked');
      const text = (await lack.locator('.text').boundingBox())!;
      const button = (await lack.getByRole('button').boundingBox())!;
      expect(button.y).toBeGreaterThanOrEqual(text.y + text.height);
      expect(text.width).toBeGreaterThan(300);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBe(0);
      await expectAccessible(page, 'app-summary-step');
      await expect(page).toHaveScreenshot(`onboarding-10-openai-${language}-phone.png`, {
        fullPage: true,
      });
    });

    test(`keeps long lists and a long word of page 10 within the width, ${language}`, async ({
      page,
      request,
    }) => {
      await emptyDatabase(request);
      await open(page);
      await page.locator('app-language-step label', { hasText: spoken.language }).click();
      const next = page.getByRole('button', { name: spoken.next, exact: true });
      await walkFrom(page, 1, 3, { next: spoken.next });
      const field = page.locator('app-search-words-step .add .field');
      for (const word of MANY_WORDS) {
        await field.fill(word);
        await field.press('Enter');
      }
      await walkFrom(page, 3, 7, { next: spoken.next });
      await expect(page.locator('app-sites-step .src').first()).toBeVisible();
      for (const site of await page.locator('app-sites-step .src .switch').all())
        await site.click();
      await page.locator('app-sites-step .sched .switch').click();
      await next.click();
      await page.locator('app-evaluate-step .mode label', { hasText: spoken.builtin }).click();
      await next.click();
      await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
      await walkFrom(page, 9, 10, { next: spoken.next });

      const rows = page.locator('app-summary-step .sum li');
      await expect(rows.filter({ hasText: MANY_WORDS[0] })).not.toHaveCount(0);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBe(0);
      expect(await misplacedChange(page)).toEqual([]);
    });
  }
});

for (const colorScheme of ['light', 'dark'] as const) {
  test.describe(`Onboarding steps by name on a phone, ${colorScheme}`, () => {
    test.use({ ...LOOKS.phone, colorScheme, reducedMotion: 'reduce' });

    test('open from the caption over the page, each 40px tall', async ({ page, request }) => {
      await emptyDatabase(request);
      await open(page);
      await page.locator('app-language-step label', { hasText: SPOKEN.de.language }).click();
      const heading = page.getByRole('heading', { level: 1 });
      await page.getByRole('button', { name: SPOKEN.de.next, exact: true }).click();
      await expect(heading).toBeFocused();
      const caption = page.getByRole('button', { name: /^Schritt 2 von 10/ });
      const names = page.locator('.rail .nm');
      await expect(names.first()).toBeHidden();
      expect((await caption.boundingBox())?.height).toBeGreaterThanOrEqual(40);
      const below = await heading.boundingBox();

      await caption.click();

      await expect(caption).toHaveAttribute('aria-expanded', 'true');
      await expect(names).toHaveCount(10);
      for (const step of await page.locator('.rail .step').all()) {
        await expect(step).toBeInViewport({ ratio: 1 });
        expect((await step.boundingBox())?.height).toBeGreaterThanOrEqual(40);
      }
      for (const name of await names.all()) await expectReadsInFull(name);
      expect(await heading.boundingBox()).toEqual(below);
      await expectAccessible(page, 'app-onboarding-page');
      await expect(page).toHaveScreenshot(`onboarding-steps-phone-${colorScheme}.png`);

      await page.keyboard.press('Escape');
      await expect(names.first()).toBeHidden();
      await expect(caption).toBeFocused();
      await caption.click();
      await page.locator('.rail a.step').click();
      await expect(names.first()).toBeHidden();
      await expect(page.getByRole('button', { name: /^Schritt 1 von 10/ })).toBeVisible();
    });
  });
}
