import { type Locator, type Page } from '@playwright/test';
import {
  expect,
  expectAccessible,
  layoutShifts,
  lowControls,
  scrollsSideways,
  shiftScore,
  speaking,
  test,
} from './fixtures';

/** Each part of Settings with what shows once all its reads answered. */
const PARTS = [
  ['proposals', 'app-proposals-page .seg'],
  ['criteria', 'app-criteria-part'],
  ['sources', 'app-source-card'],
  ['title-rules', 'app-title-rules-page textarea'],
  ['schedule', 'app-schedule-page input[role=switch]'],
  ['places', 'app-place-list'],
  ['export', 'app-export-page h4'],
  ['ai', 'app-ai-page app-task-row'],
  ['language', 'app-language-page input[type=radio]'],
] as const;

/** The labels, headings and buttons of `host` whose words do not fit their box or may break inside a word. */
function cutLabels(host: Locator): Promise<string[]> {
  return host.evaluate((element) =>
    [
      ...element.querySelectorAll<HTMLElement>(
        'h2, h3, h4, button, summary, label, .field-label, dt, option',
      ),
    ]
      .filter((label) => label.offsetParent !== null)
      .filter((label) => {
        const style = getComputedStyle(label);
        return (
          style.overflowWrap === 'anywhere' ||
          style.wordBreak === 'break-all' ||
          label.scrollWidth > label.clientWidth + 1
        );
      })
      .map((label) => label.textContent?.replace(/\s+/g, ' ').trim() ?? ''),
  );
}

/** The visible fields and disclosure lines of `host` lower than 40px, by what names them. */
function lowFields(host: Locator): Promise<string[]> {
  return host.evaluate((element) =>
    [
      ...element.querySelectorAll<HTMLElement>(
        'summary, input:not([type=radio]):not([type=checkbox]):not([type=file]), select, textarea',
      ),
    ]
      .filter((field) => field.offsetParent !== null)
      .filter((field) => field.getBoundingClientRect().height < 40)
      .map(
        (field) =>
          `${field.tagName.toLowerCase()} ${field.getAttribute('placeholder') ?? field.textContent?.trim() ?? ''}`,
      ),
  );
}

async function openPart(page: Page, part: string, ready: string): Promise<void> {
  await page.goto(`/settings/${part}`);
  await expect(page.locator(ready).first()).toBeVisible();
}

test.describe('Settings on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  for (const language of ['en', 'ru', 'de'] as const) {
    test(`every part keeps still, fits the width and has controls of 40px in ${language}`, async ({
      page,
    }) => {
      test.setTimeout(120_000);
      await speaking(page, language);
      await openPart(page, 'language', 'app-language-page input[type=radio]');
      for (const [part, ready] of PARTS) {
        await openPart(page, part, ready);
        await expect(page.locator('html')).toHaveAttribute('lang', language);
        const host = page.locator('app-settings-page');

        const shifts = await layoutShifts(page);
        expect.soft(shiftScore(shifts), `${part} moves: ${shifts.join('\n')}`).toBeLessThan(0.005);
        expect
          .soft(
            await page.evaluate(
              () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
            ),
            `${part} scrolls sideways`,
          )
          .toBe(0);
        expect.soft(await lowControls(host), `${part} has controls under 40px`).toEqual([]);
        expect.soft(await lowFields(host), `${part} has fields under 40px`).toEqual([]);
        expect.soft(await cutLabels(host), `${part} cuts a label`).toEqual([]);
      }
    });
  }

  for (const language of ['en', 'ru', 'de'] as const) {
    test(`keeps each preset of the models in one line in ${language}`, async ({ page }) => {
      await speaking(page, language);
      await openPart(page, 'ai', 'app-ai-page app-task-row');
      await expect(page.locator('html')).toHaveAttribute('lang', language);

      const presets = page.locator('app-ai-page [role=group]').first().getByRole('button');

      await expect(presets).toHaveCount(3);
      for (const preset of await presets.all()) {
        expect((await preset.boundingBox())?.height).toBeLessThan(50);
      }
    });
  }

  test('goes to the part chosen in the one select of a phone', async ({ page }) => {
    await openPart(page, 'language', 'app-language-page input[type=radio]');
    const select = page.getByRole('combobox', { name: 'Settings' });
    await expect(select).toHaveValue('language');

    await select.selectOption('schedule');

    await expect(page).toHaveURL(/\/settings\/schedule$/);
    await expect(page.locator('app-schedule-page input[role=switch]')).toBeVisible();
  });

  test('pins the save bar to the foot of the window while a change waits', async ({ page }) => {
    await openPart(page, 'schedule', 'app-schedule-page input[role=switch]');
    await expect(page.locator('app-save-bar .bar')).toHaveCount(0);

    await page.locator('app-schedule-page input[type=time]').fill('07:30');

    const bar = page.locator('app-save-bar .bar');
    await expect(bar).toBeInViewport({ ratio: 1 });
    const box = await bar.boundingBox();
    expect(Math.round((box?.y ?? 0) + (box?.height ?? 0))).toBe(844);
    await page.getByRole('button', { name: 'Discard' }).click();
    await expect(bar).toHaveCount(0);
  });
});

test.describe('Title filter in the dark theme', () => {
  test.use({ colorScheme: 'dark' });

  test('passes the accessibility checks with its audit', async ({ page }) => {
    await openPart(page, 'title-rules', 'app-title-audit tbody tr');
    await expectAccessible(page, 'app-title-rules-page');
  });
});

test.describe('Title filter audit on a phone', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('scrolls its wide table inside the box, not the page', async ({ page }) => {
    await openPart(page, 'title-rules', 'app-title-audit tbody tr');
    const box = page.getByRole('region', { name: 'Pass words' });
    const last = box.getByRole('columnheader').last();
    await expect(last).not.toBeInViewport();
    expect(await scrollsSideways(page.locator('app-title-audit'))).toBe(false);

    await last.scrollIntoViewIfNeeded();

    await expect(last).toBeInViewport({ ratio: 1 });
    expect(await box.evaluate((element) => element.scrollLeft)).toBeGreaterThan(0);
    expect(await scrollsSideways(page.locator('app-title-audit'))).toBe(false);
    await expectAccessible(page, 'app-title-rules-page');
  });
});
