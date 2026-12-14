import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, expectReadsInFull, SERVER, test } from './fixtures';

/** Pages 3 to 6 of Onboarding on a database without settings (`/e2e/reset-empty`). */

async function emptyDatabase(request: APIRequestContext): Promise<void> {
  const response = await request.post(`${SERVER}/e2e/reset-empty`);
  expect(response.status()).toBe(204);
}

async function heading(page: Page, name: string): Promise<void> {
  await expect(page.getByRole('heading', { level: 1, name })).toBeFocused();
}

async function nextByKeyboard(page: Page, name: string): Promise<void> {
  await page.getByRole('button', { name: 'Next', exact: true }).focus();
  await page.keyboard.press('Enter');
  await heading(page, name);
}

async function openPage3(page: Page, request: APIRequestContext): Promise<void> {
  await emptyDatabase(request);
  await page.goto('/');
  await expect(page).toHaveURL(/\/onboarding$/);
  await nextByKeyboard(page, 'Where are you looking for work?');
  await nextByKeyboard(page, 'What to search for in the sources?');
}

async function settled(page: Page): Promise<void> {
  await expect.poll(() => page.evaluate(() => document.getAnimations().length)).toBe(0);
}

/**
 * Clicks `target` and checks that nothing outside it changed its box: only an element whose own text was rewritten
 * may change its width. No animation runs after the click.
 */
async function expectStill(page: Page, target: Locator): Promise<void> {
  await settled(page);
  await target.hover();
  await page.evaluate(() => {
    const own = (el: Element) =>
      [...el.childNodes]
        .filter((n) => n.nodeType === Node.TEXT_NODE)
        .map((n) => n.textContent)
        .join('');
    const boxes = new Map<Element, { rect: string; text: string }>();
    for (const el of document.querySelectorAll('body *')) {
      boxes.set(el, { rect: JSON.stringify(el.getBoundingClientRect()), text: own(el) });
    }
    (window as unknown as { boxes: typeof boxes }).boxes = boxes;
  });
  await target.click();
  const moved = await target.evaluate((clicked) => {
    const own = (el: Element) =>
      [...el.childNodes]
        .filter((n) => n.nodeType === Node.TEXT_NODE)
        .map((n) => n.textContent)
        .join('');
    const boxes = (window as unknown as { boxes: Map<Element, { rect: string; text: string }> })
      .boxes;
    const out: string[] = [];
    boxes.forEach((before, el) => {
      if (clicked.contains(el) || !el.isConnected || own(el) !== before.text) return;
      if (JSON.stringify(el.getBoundingClientRect()) !== before.rect) {
        out.push(`${el.tagName.toLowerCase()}.${el.className}`);
      }
    });
    return { out, animations: document.getAnimations().length };
  });
  expect(moved).toEqual({ out: [], animations: 0 });
}

test.describe('Onboarding, pages 3 to 6', () => {
  test('are walked through with the keyboard', async ({ page, request }) => {
    await openPage3(page, request);

    await page.getByRole('button', { name: 'kotlin' }).focus();
    await page.keyboard.press('Space');
    await expect(page.getByRole('button', { name: 'kotlin' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await page.getByRole('textbox', { name: 'Add a word of your own' }).focus();
    await page.keyboard.type('rust');
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: 'Remove rust' })).toBeVisible();
    await nextByKeyboard(page, 'Which job titles to look at?');

    const fromSearch = page.getByRole('group', { name: 'From the search words' });
    await expect(fromSearch.getByRole('button', { name: 'rust' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await page.getByRole('textbox', { name: 'Add a word of your own' }).last().focus();
    await page.keyboard.type('developer');
    await page.keyboard.press('Enter');
    await expect(
      page.getByText('“developer” is in both lists: it counts as a fail word.'),
    ).toBeVisible();
    await page.getByRole('button', { name: 'Remove developer' }).focus();
    await page.keyboard.press('Enter');
    await expect(page.locator('app-title-filter-step .clash')).toBeHidden();
    await nextByKeyboard(page, 'What is unacceptable to you?');

    await page.getByRole('switch', { name: 'Use rule Role' }).focus();
    await page.keyboard.press('Space');
    await expect(
      page.getByRole('button', { name: 'Next', exact: true }),
    ).toHaveAccessibleDescription('“Role”: write what to filter, or switch it off.');
    await page
      .locator('app-hard-rule-row')
      .nth(6)
      .getByRole('button', { name: /Edit rule/ })
      .focus();
    await page.keyboard.press('Enter');
    await expect(page.locator('#rf-6')).toBeFocused();
    await page.keyboard.type('sales only');
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: /sales only/ })).toBeFocused();
    await nextByKeyboard(page, 'What makes a vacancy better or worse?');

    await page.getByRole('switch', { name: 'Consulting' }).focus();
    await page.keyboard.press('Space');
    await expect(page.locator('app-points-step .live')).toContainText('All pluses');
    await nextByKeyboard(page, 'Where to search?');
  });

  test('take a sum in each currency of Switzerland and Spain', async ({ page, request }) => {
    await openPage6WithSpain(page, request, SPOKEN.en);
    await page.getByRole('switch', { name: 'Salary range' }).focus();
    await page.keyboard.press('Space');
    const sum = page.getByRole('textbox', { name: 'target per year', exact: true });
    const next = page.getByRole('button', { name: 'Next', exact: true });

    await sum.fill('120000 CHF');
    await expect(sum).toHaveAttribute('aria-invalid', 'true');
    await expect(next).toHaveAttribute('aria-disabled', 'true');

    await sum.fill('120000 CHF, 90000 EUR');
    await expect(sum).not.toHaveAttribute('aria-invalid');
    await nextByKeyboard(page, 'Where to search?');
  });

  for (const [look, viewport] of [
    ['wide', { width: 1440, height: 900 }],
    ['phone', { width: 390, height: 844 }],
  ] as const) {
    test(`a choice moves nothing, ${look}`, async ({ page, request }) => {
      await page.setViewportSize(viewport);
      await openPage3(page, request);
      await expectStill(page, page.getByRole('button', { name: 'kotlin' }));

      await nextByKeyboard(page, 'Which job titles to look at?');
      await expectStill(page, page.getByRole('button', { name: 'intern', exact: true }));

      await nextByKeyboard(page, 'What is unacceptable to you?');
      await expectStill(page, page.getByRole('switch', { name: 'Use rule Office' }));
      await expectStill(page, page.getByRole('switch', { name: 'Use rule Country' }));

      await nextByKeyboard(page, 'What makes a vacancy better or worse?');
      await expectStill(page, page.getByRole('switch', { name: 'Remote' }));
      await expectStill(page, page.getByRole('switch', { name: 'Consulting' }));
    });
  }
});

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

const PAGES = [
  [3, 'What to search for in the sources?'],
  [4, 'Which job titles to look at?'],
  [5, 'What is unacceptable to you?'],
  [6, 'What makes a vacancy better or worse?'],
] as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Onboarding pages 3 to 6, ${look}`, () => {
    test.use({ ...options, reducedMotion: 'reduce' });

    test('look as agreed and pass axe', async ({ page, request }) => {
      await openPage3(page, request);
      for (const [n, name] of PAGES) {
        if (n > 3) await nextByKeyboard(page, name);
        await expectAccessible(page, 'app-onboarding-page');
        await expect(page).toHaveScreenshot(`onboarding-${n}-${look}.png`, { fullPage: true });
      }
    });
  });
}

const SPOKEN = {
  en: { language: 'English', next: 'Next', caption: 'in each currency: CHF, EUR' },
  ru: { language: 'Русский', next: 'Дальше', caption: 'в каждой валюте: CHF, EUR' },
  de: { language: 'Deutsch', next: 'Weiter', caption: 'in jeder Währung: CHF, EUR' },
} as const;

/** Switzerland and Spain, walked in the language `spoken`: page 6 open. */
async function openPage6WithSpain(
  page: Page,
  request: APIRequestContext,
  spoken: (typeof SPOKEN)[keyof typeof SPOKEN],
): Promise<void> {
  await emptyDatabase(request);
  await page.goto('/');
  await page.locator('app-language-step label', { hasText: spoken.language }).click();
  const next = page.getByRole('button', { name: spoken.next, exact: true });
  await next.click();
  await page.getByRole('button', { name: /· ES$/ }).click();
  for (let at = 2; at < 6; at++) {
    await next.click();
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  }
  await expect(page.locator('app-points-step')).toBeVisible();
}

test.describe('Onboarding page 6 with two currencies, phone', () => {
  test.use({ ...LOOKS.phone, reducedMotion: 'reduce' });

  for (const [language, spoken] of Object.entries(SPOKEN)) {
    test(`names both currencies under the sums, ${language}`, async ({ page, request }) => {
      await openPage6WithSpain(page, request, spoken);
      await expectAccessible(page, 'app-onboarding-page');
      const scores = page.locator('app-points-step .live p span');
      await expect(scores).toHaveCount(2);
      await expectReadsInFull(scores.first());
      await expectReadsInFull(scores.last());
      for (const field of await page.locator('app-point-row .txt, app-point-row .sum').all()) {
        expect((await field.boundingBox())?.height).toBeGreaterThanOrEqual(40);
      }

      const rows = page.locator('app-point-row').filter({ has: page.locator('.sum') });
      await expect(rows).toHaveCount(2);
      for (const [kind, row] of [
        ['target', rows.first()],
        ['floor', rows.last()],
      ] as const) {
        await expect(row.locator('.sum')).toHaveAccessibleDescription(spoken.caption);
        await expectReadsInFull(row.locator('.each'));
        // Clear of the foot, which is stuck to the bottom of the window.
        await row.evaluate((el) => el.scrollIntoView({ block: 'center' }));
        await expect(row).toHaveScreenshot(`onboarding-6-${kind}-${language}-phone.png`);
      }
    });
  }
});
