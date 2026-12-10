import { defineConfig, devices } from '@playwright/test';

/**
 * Parallel workers, each with its own server and database (`E2eWorkers` in the server's test sources): `E2E_WORKERS`,
 * by default 4 here (8 cores) and 2 on CI (2 cores).
 */
const WORKERS = Number(process.env['E2E_WORKERS'] ?? (process.env['CI'] ? 2 : 4));
/** Worker `i` talks to the server on this port plus `i` (`e2e/fixtures.ts`). */
export const FIRST_PORT = 8101;

/**
 * The browser server in the official Playwright image (`npm run e2e:docker`, `e2e/run-in-docker.sh`), next to the
 * servers and MongoDB in containers of their own: nothing of the application runs on this machine, and the screenshots
 * in `e2e/screenshots` are taken where they are compared.
 */
const BROWSER_IN_DOCKER = process.env['E2E_BROWSER_WS'];
if (!BROWSER_IN_DOCKER) {
  throw new Error('The e2e tests run only with their servers in Docker: npm run e2e:docker');
}

/**
 * End-to-end tests of the UI: `npm run e2e:docker`. One server per worker, each on a database of its own with the
 * example preset and fixed vacancies, serving the UI built for the tests. Nothing reaches a job site: the sources of
 * the test data are switched off, and the servers cannot reach beyond the loopback.
 */
export default defineConfig({
  testDir: 'e2e',
  testMatch: '**/*.e2e.ts',
  // Each worker resets its own database before each test; files are spread over the workers.
  workers: WORKERS,
  fullyParallel: false,
  forbidOnly: !!process.env['CI'],
  reporter: [['list'], ['html', { open: 'never', outputFolder: 'e2e-report' }]],
  outputDir: 'e2e-results',
  snapshotPathTemplate: '{testDir}/screenshots/{arg}{ext}',
  expect: {
    // Pixels, not a share of the page: one word changed in a row of Review is about 300 pixels, a share of 1% of
    // 1440 by 900 is 13 000. The same page renders the same in the image, so the cap is only a margin.
    toHaveScreenshot: { maxDiffPixels: 100, animations: 'disabled' },
    // The structure of a list, a table or a pane: on every level nothing missing and nothing extra, so a row of a
    // list or a column of a table deep inside the area counts too ('equal' compares the first level only).
    toMatchAriaSnapshot: { pathTemplate: '{testDir}/aria/{arg}{ext}', children: 'deep-equal' },
  },
  use: {
    trace: 'retain-on-failure',
    // The browser shares the network namespace of the servers, so it reaches them at the tests' addresses.
    connectOptions: { wsEndpoint: BROWSER_IN_DOCKER },
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } },
    },
  ],
});
