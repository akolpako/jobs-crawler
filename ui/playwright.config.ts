import { defineConfig, devices } from '@playwright/test';

/**
 * Parallel workers, each with its own server and database (`E2eWorkers` in the server's test sources): `E2E_WORKERS`,
 * by default 4 here (8 cores) and 2 on CI (2 cores).
 */
const WORKERS = Number(process.env['E2E_WORKERS'] ?? (process.env['CI'] ? 2 : 4));
/** Worker `i` talks to the server on this port plus `i` (`e2e/fixtures.ts`). */
export const FIRST_PORT = 8101;
/**
 * Chromium in the official Playwright image (`npm run e2e:docker`, `e2e/browser-in-docker.sh`). The screenshots in
 * `e2e/screenshots` are taken there: fonts render differently on macOS, so a browser on the host leaves them out.
 */
const BROWSER_IN_DOCKER = process.env['E2E_BROWSER_WS'];

/**
 * End-to-end tests of the UI: `npm run e2e`. Playwright builds the UI and starts one server per worker, each on an
 * embedded MongoDB database of its own with the example preset and fixed vacancies, serving that build. Nothing
 * reaches a job site: the sources of the test data are switched off. Servers already running on those ports are
 * reused outside CI.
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
  ignoreSnapshots: !BROWSER_IN_DOCKER,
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
    // The browser in the container reaches the UI and the server on the loopback of this machine.
    connectOptions: BROWSER_IN_DOCKER
      ? { wsEndpoint: BROWSER_IN_DOCKER, exposeNetwork: '<loopback>' }
      : undefined,
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } },
    },
  ],
  // One JVM for all the servers and one build of the UI they serve: no UI dev server and no JVM per worker, the
  // lightest on the 2 cores of CI. The servers start one after another, so the last one up means all are.
  webServer: {
    name: 'servers',
    command:
      'npx ng build --configuration development --output-path e2e-dist && cd .. && ' +
      'mvn -q spring-boot:test-run -Dspring-boot.run.main-class=io.github.akolpako.jobscrawler.E2eWorkers ' +
      `-Dspring-boot.run.arguments="${WORKERS} ui/e2e-dist/browser"`,
    url: `http://127.0.0.1:${FIRST_PORT + WORKERS - 1}/api/settings`,
    timeout: 420_000,
    reuseExistingServer: !process.env['CI'],
    stdout: 'ignore',
  },
});
