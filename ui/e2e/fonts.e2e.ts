import type { Page } from '@playwright/test';
import { expect, test } from './fixtures';

function loadedFonts(page: Page): Promise<boolean[]> {
  return page.evaluate(async () => {
    const faces = [
      '14px "Host Grotesk"',
      'italic 14px "Host Grotesk"',
      '12px "Atkinson Hyperlegible Mono"',
    ];
    await Promise.all(faces.map((face) => document.fonts.load(face)));
    return faces.map((face) => document.fonts.check(face));
  });
}

test.describe('Own fonts', () => {
  test('text and numbers are set in the fonts of the build', async ({ page }) => {
    await page.goto('/review');
    await expect(page.getByRole('heading', { level: 2 }).first()).toBeVisible();

    expect(await loadedFonts(page)).toEqual([true, true, true]);
  });

  test('the font files are served from the root of the build', async ({ request }) => {
    const answers = await Promise.all(
      [
        '/host-grotesk-latin-wght-normal.woff2',
        '/host-grotesk-latin-wght-italic.woff2',
        '/atkinson-hyperlegible-mono-latin-wght-normal.woff2',
      ].map((file) => request.get(file)),
    );

    expect(answers.map((answer) => answer.headers()['content-type'])).toEqual([
      'font/woff2',
      'font/woff2',
      'font/woff2',
    ]);
  });
});
