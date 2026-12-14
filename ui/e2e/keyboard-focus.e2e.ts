import type { Locator, Page } from '@playwright/test';

import { expect, ReviewScreen, test } from './fixtures';

/** Tab closes the menu and goes where a Tab from its button goes. */
async function expectMenuKeys(page: Page, other: Locator, menu: Locator): Promise<void> {
  await other.focus();
  await page.keyboard.press('Tab');
  await page.evaluate(() => document.activeElement!.setAttribute('data-after-other', ''));
  await other.focus();
  await page.keyboard.press('Enter');
  const items = menu.getByRole('menuitemradio');
  // The menu takes the focus once its toggle event has come.
  await expect(menu.locator(':focus')).toHaveCount(1);

  await page.keyboard.press('End');
  await expect(items.last()).toBeFocused();
  await page.keyboard.press('Home');
  await expect(items.first()).toBeFocused();
  await page.keyboard.press('Tab');

  await expect(menu).toBeHidden();
  await expect(page.locator('[data-after-other]')).toBeFocused();
}

test('the Other menu of Review takes Home, End and Tab', async ({ page }) => {
  await page.setViewportSize({ width: 900, height: 800 });
  const review = new ReviewScreen(page);
  await review.open('green');

  await expectMenuKeys(page, review.other, review.menu);
});

test.describe('on a phone', () => {
  test.use({ viewport: { width: 390, height: 500 } });

  test('the Other menu of a screen takes Home, End and Tab', async ({ page }) => {
    await page.goto('/evaluate?view=filtered');
    await expect(page.locator('app-eval-list')).toBeVisible();
    const other = page.getByRole('button', { name: 'Other lists' });

    await expectMenuKeys(page, other, page.getByRole('menu'));
  });

  for (const [screen, path] of [
    ['Rated', '/evaluate?view=rated&key=green'],
    ['Prepare', '/prepare'],
  ]) {
    test(`${screen}: a Tab that scrolls the page to the score leaves its bubble open`, async ({
      page,
    }) => {
      await page.goto(path);
      const score = page.locator('app-score .score[tabindex="0"]');
      await score.focus();
      await page.keyboard.press('Shift+Tab');
      // A window that ends above the score, so the Tab to it has to scroll.
      await page.evaluate(() => window.scrollTo(0, 0));
      const box = (await score.boundingBox())!;
      await page.setViewportSize({ width: 390, height: Math.floor(box.y) - 8 });
      await afterScrollEvents(page);

      await page.keyboard.press('Tab');
      await afterScrollEvents(page);

      await expect(score).toBeFocused();
      expect(await page.evaluate(() => window.scrollY)).toBeGreaterThan(0);
      await expect(page.locator('.tip-bubble')).toBeVisible();
    });
  }
});

/** A scroll event is dispatched with the next frame. */
async function afterScrollEvents(page: Page): Promise<void> {
  await page.evaluate(
    () => new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done))),
  );
}
