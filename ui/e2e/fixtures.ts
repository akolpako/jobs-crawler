import AxeBuilder from '@axe-core/playwright';
import {
  expect,
  test as base,
  type APIRequestContext,
  type Locator,
  type Page,
} from '@playwright/test';

import { FIRST_PORT } from '../playwright.config';

/**
 * The server of this worker, with a database of its own (`playwright.config.ts`); it serves the UI too. A worker
 * process keeps its slot, so the constant holds for every test it runs.
 */
export const SERVER = `http://127.0.0.1:${FIRST_PORT + Number(process.env['TEST_PARALLEL_INDEX'] ?? 0)}`;

/** The hosts of this machine: the UI and the server of every worker. */
const LOCAL_HOSTS = ['localhost', '127.0.0.1'];

/**
 * Every test starts from the data of `E2eData` on the server of its worker, and its page asks no host but this machine:
 * the fonts and everything else come from the build.
 */
export const test = base.extend<{ reset: void; ownHostsOnly: void }>({
  baseURL: async ({}, use) => use(SERVER),
  reset: [
    async ({ request }, use) => {
      const response = await request.post(`${SERVER}/e2e/reset`);
      expect(response.status()).toBe(204);
      await use();
    },
    { auto: true },
  ],
  ownHostsOnly: [
    async ({ page }, use) => {
      const hosts = new Set<string>();
      page.on('request', (request) => {
        const url = new URL(request.url());
        if (url.protocol === 'http:' || url.protocol === 'https:') hosts.add(url.hostname);
      });
      await use();
      expect(
        [...hosts].filter((host) => !LOCAL_HOSTS.includes(host)),
        'hosts asked',
      ).toEqual([]);
    },
    { auto: true },
  ],
});

export { expect };

/** The 60-character role of `E2eData`, the longest of the fixed vacancies. */
export const LONG_ROLE = 'Staff Software Engineer, Payments Settlement and Instant Pay';
/** The reason of the rejected vacancy of the test data: the agent's own words under Other. */
export const LONG_REASON = 'Full-stack with a large frontend share in the requirements';
/**
 * A moment on a day of `E2eData` for the browser's clock of a screenshot: "today", "this week", the day of a run and
 * the next run of the schedule read the same whatever the day and the hour the tests run.
 */
export const FRIDAY_13_NOV_ZURICH = new Date('2026-11-13T10:00:00+01:00');

/**
 * Masks for the texts that carry the day the test runs: a save, a rejection, a check, a place made from the data, each
 * stamped by the server (or by the page for a decision taken on it) during the test or the reset. A fixed clock of the
 * browser does not reach the server's stamps, and a mask covers its element, whose width follows its text: "1 Dec" is
 * narrower than "30 Nov". So each element of `widths`
 * (a CSS selector on the whole page) gets a box of that many pixels, its text cut to it; an inline one becomes an
 * inline block, the others keep their display, so nothing around the box moves.
 */
export async function dayMasks(
  page: Page,
  widths: Readonly<Record<string, number>>,
): Promise<Locator[]> {
  const masks = Object.entries(widths).map(([selector, width]) => ({
    width,
    elements: page.locator(selector),
  }));
  for (const { width, elements } of masks) {
    await expect(elements.first()).toBeVisible();
    await elements.evaluateAll(fixWidth, width);
  }
  return masks.map(({ elements }) => elements);
}

function fixWidth(elements: Element[], width: number): void {
  for (const element of elements) {
    const style = (element as HTMLElement).style;
    if (getComputedStyle(element).display === 'inline') {
      style.setProperty('display', 'inline-block', 'important');
      style.setProperty('vertical-align', 'bottom', 'important');
    }
    style.setProperty('width', `${width}px`, 'important');
    style.setProperty('max-width', 'none', 'important');
    style.setProperty('white-space', 'nowrap', 'important');
    style.setProperty('overflow', 'hidden', 'important');
  }
}

/** The line under the heading of Digest once the runs are read, in each language. */
export const LAST_COLLECTED = {
  en: 'Last collected',
  ru: 'Последний сбор',
  de: 'Zuletzt gesammelt',
} as const;

/** Waits until Digest says when the last collection ended, so the blocks that follow the runs are drawn. */
export async function expectRunsRead(
  page: Page,
  language: keyof typeof LAST_COLLECTED = 'en',
): Promise<void> {
  await expect(page.locator('app-digest-page .screen-head p')).toContainText(
    LAST_COLLECTED[language],
  );
}

/** The interface in `language`, as if the settings said so; nothing is saved. */
export async function speaking(page: Page, language: 'en' | 'ru' | 'de'): Promise<void> {
  await page.route('**/api/settings', async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, json: { ...(await response.json()), language } });
  });
}

/** The text of `element` is neither cut nor hidden behind an ellipsis: it fits its box. */
export async function expectReadsInFull(element: Locator): Promise<void> {
  await expect(element).toBeVisible();
  const box = await element.evaluate((el) => ({
    overflowX: el.scrollWidth - el.clientWidth,
    overflowY: el.scrollHeight - el.clientHeight,
  }));
  expect(box).toEqual({ overflowX: 0, overflowY: 0 });
}

/**
 * Hovering `element` opens the one bubble of the screen with `text`; the mouse then leaves to the top left corner of
 * the window.
 */
export async function expectBubble(element: Locator, text: string): Promise<void> {
  const page = element.page();
  await element.hover();
  await expect(page.locator('.tip-bubble')).toHaveText(text);
  await expect(page.locator('.tip-bubble')).toBeVisible();
  await page.mouse.move(0, 0);
}

/**
 * A finger taps 6px outside the edge of an element, inside the 40px touch area a phone gives an element 24px tall. It
 * needs a context with `hasTouch`.
 */
export async function tapOutside(element: Locator, edge: 'above' | 'below'): Promise<void> {
  const box = await element.boundingBox();
  if (!box) throw new Error('The element to tap is not shown');
  const y = edge === 'above' ? box.y - 6 : box.y + box.height + 6;
  await element.page().touchscreen.tap(box.x + box.width / 2, y);
}

/** A role that does not fit two lines ends with an ellipsis on the second; the whole of it is in its bubble. */
export async function expectCutAfterTwoLines(element: Locator, role: string): Promise<void> {
  await expectBubble(element, role);
  const box = await element.evaluate((el) => ({
    lines: Math.round(el.clientHeight / parseFloat(getComputedStyle(el).lineHeight)),
    cut: el.scrollHeight > el.clientHeight,
  }));
  expect(box).toEqual({ lines: 2, cut: true });
}

/** The visible elements of `selector` inside `row` stand in one line within it, and `row` does not scroll sideways. */
export async function expectOneRow(row: Locator, selector: string): Promise<void> {
  const layout = await row.evaluate((el, parts) => {
    const shown = [...el.querySelectorAll(parts)].filter(
      (part) => part.getClientRects().length > 0,
    );
    const right = el.getBoundingClientRect().right;
    return {
      scrolls: el.scrollWidth > el.clientWidth,
      inside: shown.every((part) => part.getBoundingClientRect().right <= right + 0.5),
      lines: new Set(shown.map((part) => Math.round(part.getBoundingClientRect().top))).size,
    };
  }, selector);
  expect(layout).toEqual({ scrolls: false, inside: true, lines: 1 });
}

/** Every visible element of `selector` inside `row` lies within its box, and `row` does not scroll sideways. */
export async function expectWithin(row: Locator, selector: string): Promise<void> {
  const layout = await row.evaluate((el, parts) => {
    const box = el.getBoundingClientRect();
    const shown = [...el.querySelectorAll(parts)].filter(
      (part) => part.getClientRects().length > 0,
    );
    return {
      scrolls: el.scrollWidth > el.clientWidth,
      inside: shown.every((part) => {
        const rect = part.getBoundingClientRect();
        return rect.left >= box.left - 0.5 && rect.right <= box.right + 0.5;
      }),
    };
  }, selector);
  expect(layout).toEqual({ scrolls: false, inside: true });
}

/** The text of `element` ends with an ellipsis on one line; the whole of it is in its bubble. */
export async function expectCutInOneLine(element: Locator, text: string): Promise<void> {
  await expectBubble(element, text);
  const cut = await element.evaluate(
    (el) => el.scrollWidth > el.clientWidth && getComputedStyle(el).textOverflow === 'ellipsis',
  );
  expect(cut).toBe(true);
}

/**
 * With the key strip hidden, the "Keys" button in the corner of the sheet covers nothing of the reading pane once
 * it is scrolled to its end: the lowest box of the pane's content ends above the button.
 */
export async function expectKeysClearOfPane(page: Page): Promise<void> {
  const show = page.getByRole('button', { name: 'Keys', exact: true });
  await expect(show).toBeVisible();
  const pane = page.locator('app-sheet section.pane');
  const overflow = await pane.evaluate((el) => el.scrollHeight - el.clientHeight);
  expect(overflow).toBeGreaterThan(0);
  const contentBottom = await pane.evaluate((el) => {
    el.scrollTop = el.scrollHeight;
    return Math.max(
      ...Array.from(el.querySelectorAll('*'))
        .map((child) => child.getBoundingClientRect())
        .filter((box) => box.height > 0)
        .map((box) => box.bottom),
    );
  });
  const button = await show.boundingBox();
  expect(contentBottom).toBeLessThanOrEqual(button?.y ?? 0);
}

/** The axe checks of WCAG 2.1 A and AA, colour contrast included, pass inside the element `selector`. */
export async function expectAccessible(page: Page, selector: string): Promise<void> {
  const results = await new AxeBuilder({ page })
    .include(selector)
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(
    results.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target).join(' ')}`),
  ).toEqual([]);
}

/**
 * The ARIA snapshot `name` (in `e2e/aria`) holds the structure of `area`: what it has, without a part missing or one
 * too many on any level (`children: 'deep-equal'` in `playwright.config.ts`), so a row of a list or a column of a
 * table counts too. The ids of stored documents in its links read `:id`, since a reset stores the data under new ids.
 */
export async function expectStructure(area: Locator, name: string): Promise<void> {
  await area.evaluate((root) =>
    root.querySelectorAll('a[href]').forEach((link) => {
      link.setAttribute('href', link.getAttribute('href')!.replace(/[0-9a-f]{24}/g, ':id'));
    }),
  );
  await expect(area).toMatchAriaSnapshot({ name });
}

/** The Review screen and what the tests look at on it. */
export class ReviewScreen {
  /** The lists: tabs, and below 1180px the Other button with its menu. */
  readonly lists: Locator;
  readonly other: Locator;
  readonly menu: Locator;
  readonly rows: Locator;
  readonly current: Locator;
  readonly pane: Locator;
  readonly reasons: Locator;

  constructor(readonly page: Page) {
    this.lists = page.locator('app-list-nav');
    this.other = page.locator('app-list-nav .other-btn');
    this.menu = page.getByRole('menu', { name: 'Other lists' });
    this.rows = page.locator('li[app-vacancy-row]');
    this.current = page.locator('li[app-vacancy-row][aria-current="true"]');
    this.pane = page.locator('app-sheet app-vacancy-preview:not(.compact)');
    this.reasons = page.getByRole('group', { name: /Why not\?/ });
  }

  async open(list?: string): Promise<void> {
    await this.page.goto(list ? `/review?list=${list}` : '/review');
    await expect(this.current).toBeVisible();
  }

  row(role: string): Locator {
    return this.rows.filter({
      has: this.page.locator('.role', { hasText: new RegExp(`^${escape(role)}$`) }),
    });
  }

  tab(name: string): Locator {
    return this.page
      .getByRole('tab')
      .filter({ has: this.page.locator('.name', { hasText: name }) });
  }

  count(name: string): Locator {
    return this.tab(name).locator('.n');
  }

  async press(...keys: string[]): Promise<void> {
    for (const key of keys) await this.page.keyboard.press(key);
  }

  async idOf(role: string): Promise<string> {
    const id = await this.row(role).getAttribute('data-id');
    expect(id).not.toBeNull();
    return id!;
  }
}

/** The vacancy as the server has it now. */
export async function stored(
  request: APIRequestContext,
  id: string,
): Promise<{ status: string; rejectReason: string | null; watched: boolean }> {
  const response = await request.get(`${SERVER}/api/vacancies/${id}`);
  expect(response.ok()).toBe(true);
  return response.json();
}

function escape(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Takes the pointer and the focus off the page, so no bubble stands over a screenshot. */
export async function withoutBubble(page: Page): Promise<void> {
  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.mouse.move(0, 0);
  await expect(page.locator('.tip-bubble')).toBeHidden();
}

/** Whether the page, or a box around `inner` that can scroll, scrolls sideways. */
export async function scrollsSideways(inner: Locator): Promise<boolean> {
  return inner.evaluate((element) => {
    const page = document.scrollingElement;
    if (page && page.scrollWidth > page.clientWidth) {
      return true;
    }
    for (let at: Element | null = element; at; at = at.parentElement) {
      const overflow = getComputedStyle(at).overflowX;
      if ((overflow === 'auto' || overflow === 'scroll') && at.scrollWidth > at.clientWidth) {
        return true;
      }
    }
    return false;
  });
}

/**
 * How tall the target of a finger on `element` is: the points above and below its middle that a press gives to it, on
 * its own box or on a touch area around it.
 */
export async function touchHeight(element: Locator): Promise<number> {
  return element.evaluate((el) => {
    el.scrollIntoView({ block: 'center' });
    const box = el.getBoundingClientRect();
    const x = box.left + box.width / 2;
    const middle = box.top + box.height / 2;
    const reaches = (y: number) => el.contains(document.elementFromPoint(x, y));
    let top = middle;
    while (middle - top < 40 && reaches(top - 0.5)) top -= 0.5;
    let bottom = middle;
    while (bottom - middle < 40 && reaches(bottom + 0.5)) bottom += 0.5;
    return Math.round(bottom - top);
  });
}

/** The visible buttons, links and tabs inside `host` lower than 40px, by their text. */
export async function lowControls(host: Locator): Promise<string[]> {
  return host.evaluate((element) =>
    [...element.querySelectorAll<HTMLElement>('button, a.btn, [role=tab]')]
      .filter((control) => control.offsetParent !== null)
      .filter((control) => control.getBoundingClientRect().height < 40)
      .map((control) => control.textContent?.trim() ?? ''),
  );
}

/** The layout shifts of the page so far that no input caused: the size of each and what moved. */
export function layoutShifts(page: Page): Promise<string[]> {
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

/**
 * The layout shift score of `layoutShifts`: a strip that settles by a few thousandths as its counts arrive is no move
 * of the page.
 */
export function shiftScore(shifts: string[]): number {
  return shifts.reduce((sum, shift) => sum + Number(shift.split(':')[0]), 0);
}
