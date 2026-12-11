import {
  expect,
  expectAccessible,
  expectRunsRead,
  FRIDAY_13_NOV_ZURICH,
  SERVER,
  test,
} from './fixtures';

/**
 * Digest beyond its look in `screens.e2e.ts`: the bubble of a funnel branch opened by the keyboard, in each look, and
 * no fact left to a native tooltip.
 */

const LOOKS = {
  light: { colorScheme: 'light', viewport: { width: 1440, height: 900 } },
  dark: { colorScheme: 'dark', viewport: { width: 1440, height: 900 } },
  phone: { colorScheme: 'light', viewport: { width: 390, height: 844 } },
} as const;

for (const [look, options] of Object.entries(LOOKS)) {
  test.describe(`Digest, ${look}`, () => {
    test.use(options);

    test('opens the bubble of a funnel branch from the keyboard as agreed', async ({
      page,
      request,
    }) => {
      await page.clock.setFixedTime(FRIDAY_13_NOV_ZURICH);
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expectRunsRead(page);
      const branch = page.locator('app-funnel g[role=img]', { has: page.locator('path.exit') });

      await branch.first().focus();

      const bubble = page.locator('.tip-bubble');
      await expect(bubble).toBeVisible();
      await expect(bubble).toHaveText((await branch.first().getAttribute('aria-label')) ?? '');
      await expect(page).toHaveScreenshot(`digest-funnel-bubble-${look}.png`);
      await expectAccessible(page, 'app-digest-page, .tip-bubble');
      await expect(page.locator('app-digest-page [title]')).toHaveCount(0);
    });
  });
}
