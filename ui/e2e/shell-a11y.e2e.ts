import { type Locator, type Page } from '@playwright/test';
import { expect, expectAccessible, ReviewScreen, SERVER, test } from './fixtures';

const WIDE = { width: 1440, height: 900 } as const;

const PHONE = { width: 390, height: 844 } as const;

/** The levels of the headings inside `area`, in the order of the page. */
function headingLevels(area: Locator): Promise<number[]> {
  return area.evaluate((root) =>
    [...root.querySelectorAll('h1, h2, h3, h4, h5, h6')].map((h) => Number(h.tagName[1])),
  );
}

/** Each heading is at most one level below the one before it. */
function skippedLevels(levels: number[]): string[] {
  return levels
    .slice(1)
    .flatMap((level, i) => (level > levels[i] + 1 ? [`h${levels[i]} → h${level}`] : []));
}

/** How far the page reaches past its window sideways. */
function sidewaysOverflow(page: Page): Promise<number> {
  return page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
}

test.describe('Shell', () => {
  test('the first Tab reaches a link that moves the focus into the main landmark', async ({
    page,
  }) => {
    await page.goto('/collect/runs');
    await expect(page.getByRole('main').getByRole('heading', { level: 2 }).first()).toBeVisible();

    await page.keyboard.press('Tab');
    const skip = page.getByRole('link', { name: 'Skip to content' });
    await expect(skip).toBeFocused();
    await expect(skip).toBeInViewport();
    await page.keyboard.press('Enter');

    await expect(page.getByRole('main')).toBeFocused();
    await expect(page).toHaveURL(/\/collect\/runs$/);
  });

  test.describe('on a phone', () => {
    test.use({ viewport: PHONE });

    test('keeps the title of the screen for a screen reader', async ({ page }) => {
      await page.goto('/collect/runs');

      await expect(page.getByRole('heading', { level: 1, name: 'Collect' })).toBeAttached();
      await expect(page.getByRole('heading', { level: 1 })).toHaveCSS('height', '1px');
    });

    test('keeps the rail one row high while the screen waits for the server', async ({ page }) => {
      await page.route(/\/api\/(runs|pipeline|sources)/, () => undefined);
      await page.goto('/collect/runs');
      const rail = page.getByRole('navigation', { name: 'Main' });
      await expect(rail).toBeVisible();

      expect((await rail.boundingBox())!.height).toBeLessThan(60);
    });

    test('gives every play button of the strip a 40px press on all four sides', async ({
      page,
    }) => {
      await page.goto('/evaluate');
      const buttons = page.locator('app-pipeline li.stage .run');
      await expect(buttons.first()).toBeVisible();

      const presses = await buttons.evaluateAll((runs) =>
        runs.map((run) => {
          const box = run.getBoundingClientRect();
          const x = box.left + box.width / 2;
          const y = box.top + box.height / 2;
          const reaches = (dx: number, dy: number) =>
            document.elementFromPoint(x + dx, y + dy)?.closest('.run') === run;
          return {
            width: box.width,
            left: reaches(-19, 0),
            right: reaches(19, 0),
            above: reaches(0, -19),
            below: reaches(0, 19),
          };
        }),
      );

      expect(presses.length).toBeGreaterThan(1);
      expect(presses).toEqual(
        presses.map(() => ({ width: 20, left: true, right: true, above: true, below: true })),
      );
    });

    test('Digest does not scroll sideways with the stages of a run', async ({ page, request }) => {
      await request.post(`${SERVER}/e2e/runs`);
      await page.goto('/digest');
      await expect(page.locator('.stage-facts').getByText(/last run/)).toBeVisible();

      expect(await sidewaysOverflow(page)).toBe(0);
    });

    test('the Repeat choices of the schedule wrap inside the window', async ({ page }) => {
      await page.goto('/settings/schedule');
      const buttons = page.locator('.repeat .seg button');
      await expect(buttons.first()).toBeVisible();

      const outside = await buttons.evaluateAll(
        (items) => items.filter((b) => b.getBoundingClientRect().right > window.innerWidth).length,
      );

      expect(outside).toBe(0);
      expect(await sidewaysOverflow(page)).toBe(0);
    });
  });

  test('the Other menu of Review rings the focused list', async ({ page }) => {
    await page.setViewportSize({ width: 1024, height: 900 });
    const review = new ReviewScreen(page);
    await review.open();
    await review.other.focus();
    await page.keyboard.press('Enter');
    const item = review.menu.getByRole('menuitemradio').first();

    await item.focus();

    await expect(item).toHaveCSS('outline-style', 'solid');
    await expect(item).toHaveCSS('outline-width', '2px');
  });
});

/** The layout shifts of the page so far that no input caused: the size of each and what moved. */
function layoutShifts(page: Page): Promise<string[]> {
  return page.evaluate(
    () =>
      new Promise<string[]>((resolve) => {
        new PerformanceObserver((list) => {
          const shifts = list.getEntries() as (PerformanceEntry & {
            value: number;
            hadRecentInput: boolean;
            sources: { node: Node | null }[];
          })[];
          resolve(
            shifts
              .filter((shift) => !shift.hadRecentInput)
              .map(
                (shift) =>
                  `${shift.value.toFixed(3)}: ${shift.sources
                    .map((source) => {
                      const node = source.node;
                      return node instanceof Element
                        ? `${node.tagName.toLowerCase()}.${[...node.classList].join('.')}`
                        : String(node?.nodeName);
                    })
                    .join(' ')}`,
              ),
          );
        }).observe({ type: 'layout-shift', buffered: true });
        setTimeout(() => resolve([]), 500);
      }),
  );
}

/** The last run under the Collect tile of Digest once the runs are read. */
const LAST_RUN = { en: 'last run', de: 'letzter Lauf' } as const;

test.describe('Digest while it loads', () => {
  test('shows only its title until the pipeline answers', async ({ page }) => {
    let release: () => void = () => undefined;
    const held = new Promise<void>((resolve) => (release = resolve));
    await page.route('**/api/pipeline', async (route) => {
      await held;
      await route.continue();
    });
    await page.goto('/digest');
    await expect(page.getByRole('heading', { level: 1, name: 'Digest' })).toBeVisible();
    await expect(page.locator('app-digest-page [role=status]')).toBeVisible();
    await expect(page.locator('app-digest-page app-data-table')).toHaveCount(0);

    release();

    await expect(page.locator('app-digest-page app-data-table')).toBeVisible();
  });

  for (const [name, viewport] of [
    ['phone', PHONE],
    ['wide window', WIDE],
  ] as const) {
    for (const language of ['en', 'de'] as const) {
      test(`moves nothing once its reads answer: ${name}, ${language}`, async ({
        page,
        request,
      }) => {
        await page.setViewportSize(viewport);
        if (language === 'de') {
          await page.goto('/settings/language');
          await page.locator('app-language-page input[value=de]').check();
          await expect(page.locator('html')).toHaveAttribute('lang', 'de');
        }
        await request.post(`${SERVER}/e2e/runs`);

        await page.goto('/digest');
        await expect(page.locator('.stage-facts').getByText(LAST_RUN[language])).toBeVisible();
        await expect(page.locator('app-digest-page app-data-table tbody tr').first()).toBeVisible();

        expect(await layoutShifts(page)).toEqual([]);
      });
    }
  }
});

test.describe('Collect keeps its lists in the address', () => {
  test('Raw: the segment and the search survive a reload and Back', async ({ page }) => {
    await page.goto('/collect/raw');
    await page.getByRole('button', { name: /Filtered by title/ }).click();
    await page.getByRole('searchbox').fill('java');
    await expect(page).toHaveURL(/view=title/);
    await expect(page).toHaveURL(/q=java/);

    await page.reload();

    await expect(page.getByRole('button', { name: /Filtered by title/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.getByRole('searchbox')).toHaveValue('java');
    await page.goto('/digest');
    await page.goBack();
    await expect(page.getByRole('searchbox')).toHaveValue('java');
  });

  test('Runs: the picked start survives a reload and Back', async ({ page, request }) => {
    await request.post(`${SERVER}/e2e/runs`);
    await page.goto('/collect/runs');
    const rows = page.locator('app-run-list button');
    await rows.nth(1).click();
    await expect(page).toHaveURL(/launch=/);
    const title = await page.locator('[pane] h2').textContent();

    await page.reload();

    await expect(rows.nth(1)).toHaveAttribute('aria-pressed', 'true');
    await expect(page.locator('[pane] h2')).toHaveText(title!);
    await page.goto('/digest');
    await page.goBack();
    await expect(rows.nth(1)).toHaveAttribute('aria-pressed', 'true');
  });
});

/** Every screen in the shell; Vacancy is opened by `openVacancy`. */
const ROUTES = [
  '/digest',
  '/collect/runs',
  '/collect/raw',
  '/collect/duplicates',
  '/evaluate',
  '/review',
  '/prepare',
  '/applied',
  '/companies',
  '/settings/proposals',
  '/settings/criteria',
  '/settings/sources',
  '/settings/title-rules',
  '/settings/schedule',
  '/settings/places',
  '/settings/export',
  '/settings/language',
  '/settings/ai',
] as const;

async function openVacancy(page: Page): Promise<void> {
  const found = await page.request.get(`${SERVER}/api/vacancies`);
  const items = ((await found.json()) as { items: { id: string }[] }).items;
  await page.goto(`/vacancy/${items[0].id}`);
  await expect(page.locator('app-vacancy-page h1')).toBeVisible();
}

/** Waits for the screen's content, then gives the levels of all headings of the page. */
async function pageHeadings(page: Page): Promise<number[]> {
  await expect(page.locator('main :is(h2, h3)').first()).toBeAttached();
  return headingLevels(page.locator('body'));
}

test.describe('Headings', () => {
  for (const [name, viewport] of [
    ['phone', PHONE],
    ['wide window', WIDE],
  ] as const) {
    test.describe(`on a ${name}`, () => {
      test.use({ viewport });

      for (const route of ROUTES) {
        test(`${route} starts with one h1 and skips no level`, async ({ page }) => {
          await page.goto(route);

          const levels = await pageHeadings(page);

          expect(levels.filter((level) => level === 1)).toEqual([1]);
          expect(levels[0]).toBe(1);
          expect(skippedLevels(levels)).toEqual([]);
        });
      }

      test('a vacancy starts with one h1 and skips no level', async ({ page }) => {
        await openVacancy(page);

        const levels = await pageHeadings(page);

        expect(levels.filter((level) => level === 1)).toEqual([1]);
        expect(levels[0]).toBe(1);
        expect(skippedLevels(levels)).toEqual([]);
      });
    });
  }

  test('the pane of a run skips no level and passes the accessibility checks', async ({
    page,
    request,
  }) => {
    await request.post(`${SERVER}/e2e/runs`);
    await page.goto('/collect/runs');
    await expect(page.locator('[pane] h2')).toBeVisible();

    expect(skippedLevels(await headingLevels(page.locator('app-runs-page')))).toEqual([]);
    await expectAccessible(page, 'app-runs-page');
  });

  test('the pane of a pair skips no level and passes the accessibility checks', async ({
    page,
  }) => {
    await page.goto('/collect/duplicates');
    await expect(page.locator('[pane] h2')).toBeVisible();

    expect(skippedLevels(await headingLevels(page.locator('app-duplicates-page [pane]')))).toEqual(
      [],
    );
    await expectAccessible(page, 'app-duplicates-page');
  });
});
