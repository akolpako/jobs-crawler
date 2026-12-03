import type { Page } from '@playwright/test';
import { expect, test } from './fixtures';

const SCREENS = [
  '/digest',
  '/collect/runs',
  '/collect/raw',
  '/collect/duplicates',
  '/evaluate',
  '/review',
  '/prepare',
  '/applied',
  '/companies',
  '/settings/criteria',
  '/settings/sources',
  '/settings/places',
  '/settings/proposals',
  '/settings/schedule',
  '/settings/export',
  '/settings/title-rules',
];

const LOCAL_HOSTS = ['localhost', '127.0.0.1'];

function requestedHosts(page: Page): Set<string> {
  const hosts = new Set<string>();
  page.on('request', (request) => {
    const url = new URL(request.url());
    if (url.protocol === 'http:' || url.protocol === 'https:') hosts.add(url.hostname);
  });
  return hosts;
}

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
  for (const path of SCREENS) {
    test(`${path} asks no host but this one`, async ({ page }) => {
      const hosts = requestedHosts(page);

      await page.goto(path);
      await page.waitForLoadState('networkidle');

      expect([...hosts].filter((host) => !LOCAL_HOSTS.includes(host))).toEqual([]);
    });
  }

  test('text and numbers are set in the fonts of the build', async ({ page }) => {
    await page.goto('/review');
    await page.waitForLoadState('networkidle');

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
