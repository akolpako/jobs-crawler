import { type APIRequestContext, type Locator, type Page } from '@playwright/test';
import { dayMasks, expect, expectAccessible, expectBubble, SERVER, test } from './fixtures';

interface StoredPlace {
  place: { id: string; kind: string; name: string; parentId: string | null; version: number };
  spellings: { raw: string }[];
  towns: { state: string } | null;
}

/** Settings → Places on the places of `E2eData`. */
class PlacesScreen {
  readonly duplicates: Locator;
  readonly unrecognised: Locator;
  readonly noPlace: Locator;
  readonly tree: Locator;
  readonly detail: Locator;
  readonly dialog: Locator;
  readonly question: Locator;

  constructor(readonly page: Page) {
    this.duplicates = page.locator('section[aria-label="Possible duplicate places"]');
    this.unrecognised = page.locator('section[aria-label="Unrecognised places"]');
    this.noPlace = page.locator('section[aria-label="No place"]');
    this.tree = page.locator('section[aria-label="All places"]');
    this.detail = page.locator('.pdetail');
    this.dialog = page.getByRole('dialog');
    this.question = page.getByRole('alertdialog');
  }

  async open(query = ''): Promise<void> {
    await this.page.goto(`/settings/places${query}`);
    await expect(this.page.getByRole('heading', { name: 'Places', exact: true })).toBeVisible();
  }

  line(name: string): Locator {
    return this.tree
      .locator('.prow')
      .filter({ has: this.page.getByRole('button', { name, exact: true }) });
  }

  names(): Locator {
    return this.tree.locator('.prow .open');
  }

  /** The search of the dialog, or of the form of a place of one's own. */
  search(): Locator {
    return this.dialog.getByRole('combobox').first();
  }

  towns(): Locator {
    return this.tree.locator('.cstate');
  }

  row(spelling: string): Locator {
    return this.unrecognised.locator('.uline').filter({ hasText: spelling });
  }

  noPlaceRow(spelling: string): Locator {
    return this.noPlace.locator('.uline').filter({ hasText: spelling });
  }

  /** Decides in the dialog that an unrecognised spelling gets no place. */
  async giveNoPlace(spelling: string): Promise<void> {
    await this.row(spelling).getByRole('button').click();
    await this.option(/^No place/).click();
    await this.dialog.getByRole('button', { name: 'Save' }).click();
    await expect(this.dialog).toHaveCount(0);
    await expect(this.noPlaceRow(spelling)).toBeVisible();
  }

  option(name: string | RegExp): Locator {
    return this.dialog.getByRole('option', { name });
  }

  async show(name: string): Promise<void> {
    await this.line(name).first().locator('.open').click();
    await expect(this.detail).toBeVisible();
  }

  /** The height of the dialog with the mouse over each of its options in turn, top to bottom. */
  async heightsWhileHovering(): Promise<number[]> {
    const heights: number[] = [];
    for (const option of await this.dialog.getByRole('option').all()) {
      await option.hover();
      heights.push((await this.dialog.boundingBox())!.height);
    }
    return heights;
  }

  /** The dates of today at 1440px: the places are made when the data is stored. */
  async dates(): Promise<{ mask: Locator[] }> {
    return {
      mask: await dayMasks(this.page, { '.pdetail .bar .meta': 300, '.pdetail .when': 100 }),
    };
  }
}

async function stored(request: APIRequestContext): Promise<StoredPlace[]> {
  const response = await request.get(`${SERVER}/api/places`);
  expect(response.ok()).toBe(true);
  return (await response.json()).places;
}

async function storedPlace(
  request: APIRequestContext,
  name: string,
  kind = 'city',
): Promise<StoredPlace> {
  const found = (await stored(request)).filter(
    (entry) => entry.place.name === name && entry.place.kind === kind,
  );
  expect(found.length).toBeGreaterThan(0);
  return found[0];
}

async function callTool(
  request: APIRequestContext,
  name: string,
  args: Record<string, unknown>,
): Promise<string> {
  const response = await request.post(`${SERVER}/mcp`, {
    headers: { Accept: 'application/json, text/event-stream' },
    data: { jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name, arguments: args } },
  });
  const { result } = await response.json();
  expect(result.isError, result.content[0].text).toBeFalsy();
  return result.content[0].text;
}

/**
 * The agent finds the waiting spelling in Madrid. Spain is not a country of the user's sources, so the server stores
 * it without a file of its towns.
 */
async function agentStoresSpain(request: APIRequestContext): Promise<void> {
  const { batchId } = JSON.parse(
    await callTool(request, 'evaluation_next_batch', { stage: 'filter', size: 1 }),
  );
  const madrid = [
    { kind: 'country', code: 'ES' },
    { kind: 'city', name: 'Madrid' },
  ];
  await callTool(request, 'evaluation_submit_filter', {
    batchId,
    places: [{ key: 'wabern bei bern', paths: [madrid] }],
  });
  expect((await storedPlace(request, 'Spain', 'country')).towns).toBeNull();
}

const NOT_DOWNLOADED = 'Its towns are not downloaded. Only its larger cities are found.';

test.afterEach(async ({ page }) => {
  await page.unrouteAll({ behavior: 'ignoreErrors' });
});

test.describe('Settings, places', () => {
  let screen: PlacesScreen;

  test.beforeEach(async ({ page }) => {
    screen = new PlacesScreen(page);
  });

  test('shows what waits for the user and all places by country, without counts or what waits for the agent', async ({
    page,
  }) => {
    await screen.open();

    await expect(screen.duplicates.locator('.dupline')).toContainText('looks like');
    await expect(screen.unrecognised.locator('.raw')).toHaveText([
      'Buchs',
      'Zürich und/oder Mägenwil',
    ]);
    await expect(screen.row('Buchs').locator('.raw')).toHaveAttribute(
      'aria-description',
      'For example: Java Developer, Rheintal Mechatronik AG',
    );
    await expect(screen.line('Switzerland').locator('.pkind')).toHaveText('country');
    await expect(screen.towns()).toContainText('13 200 towns');
    await expect(screen.towns().locator('[aria-description]')).toHaveAttribute(
      'aria-description',
      /downloaded 19 Nov/,
    );
    await expect(screen.line('Zürich').locator('.pkind')).toHaveText('city and region');
    await expect(screen.line('Zürich').locator('code')).toHaveText('CH-ZH');
    await expect(screen.line('Winterthur').locator('.pkind')).toHaveText('city · Zürich');
    await expect(screen.line('Vaud').locator('.pkind')).toHaveText('region');
    await expect(page.locator('app-places-page')).not.toContainText(/vacanc|Remote/);
    await expect(page.getByText('Wabern bei Bern')).toHaveCount(0);

    const nav = page.getByRole('navigation', { name: 'Settings' });
    await expect(nav.getByRole('button', { name: /Places/ })).toContainText('3');
    await expectBubble(
      page.locator('app-rail a[href="/settings"]'),
      'Settings: 3 wait for you: 3 places',
    );
  });

  test('marks an unrecognised spelling with a known place and a small town the server knows', async ({
    page,
    request,
  }) => {
    await screen.open();
    await screen.row('Zürich und/oder Mägenwil').getByRole('button').click();
    await expect(screen.dialog.getByLabel('Find a place')).toBeFocused();
    await expect(screen.dialog.getByRole('option').first()).toHaveText('Remote');
    await expect(screen.dialog.getByRole('button', { name: 'Save' })).toBeDisabled();

    await screen.option(/^Zürich/).click();
    await screen.search().fill('Mägenw');
    await expect(screen.dialog.getByText('Not in your places yet')).toBeVisible();
    await expect(screen.dialog.locator('.dhint')).toHaveText(
      'Adds Mägenwil and, above it, Aargau (CH-AG) and ticks it.',
    );
    await screen.option(/^Mägenwil/).click();

    await expect(screen.option(/^Mägenwil/)).toHaveAttribute('aria-selected', 'true');
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.dialog).toHaveCount(0);
    await expect(screen.row('Zürich und/oder Mägenwil').locator('.uplaces')).toHaveText(
      'Zürich, Mägenwil',
    );
    await expect(screen.unrecognised.locator('.sec-head small')).toHaveText('1');
    await expect(
      page.getByRole('navigation', { name: 'Settings' }).getByRole('button', { name: /Places/ }),
    ).toContainText('2');
    await expect(screen.line('Mägenwil').locator('.pkind')).toHaveText('city · Aargau');
    await expect(screen.line('Aargau').locator('code')).toHaveText('CH-AG');
    const unresolved = await (await request.get(`${SERVER}/api/places/unresolved`)).json();
    expect(unresolved.map((entry: { spelling: { raw: string } }) => entry.spelling.raw)).toEqual([
      'Buchs',
    ]);
  });

  test('marks a spelling as remote work; Cancel changes nothing', async ({ request }) => {
    await screen.open();
    await screen.row('Buchs').getByRole('button').click();
    await screen.option('Remote').click();
    await screen.dialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(screen.row('Buchs').locator('.uplaces')).toHaveText('');

    await screen.row('Buchs').getByRole('button').click();
    await screen.option(/^Bern/).click();
    await screen.option('Remote').click();
    await expect(screen.option(/^Bern/)).toHaveAttribute('aria-selected', 'false');
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.row('Buchs').locator('.uplaces')).toHaveText('Remote');
    const unresolved = await (await request.get(`${SERVER}/api/places/unresolved`)).json();
    expect(unresolved).toHaveLength(1);
  });

  test('gives a spelling no place: it leaves the list and the counts and is found under No place', async ({
    page,
    request,
  }) => {
    await screen.open();
    await expect(screen.noPlace).toHaveCount(0);
    await screen.row('Buchs').getByRole('button').click();
    await screen.option(/^Bern/).click();
    await screen.option(/^No place/).click();
    await expect(screen.option(/^Bern/)).toHaveAttribute('aria-selected', 'false');
    await screen.option('Remote').click();
    await expect(screen.option(/^No place/)).toHaveAttribute('aria-selected', 'false');
    await screen.option(/^No place/).click();
    await expect(screen.option('Remote')).toHaveAttribute('aria-selected', 'false');
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.unrecognised.locator('.raw')).toHaveText(['Zürich und/oder Mägenwil']);
    await expect(screen.noPlaceRow('Buchs').locator('.uplaces')).toHaveText('1 vacancy');
    await expect(screen.noPlaceRow('Buchs').locator('.raw')).toHaveAttribute(
      'aria-description',
      'For example: Java Developer, Rheintal Mechatronik AG',
    );
    await expect(screen.row('Zürich und/oder Mägenwil').getByRole('button')).toBeFocused();
    await expect(
      page.getByRole('navigation', { name: 'Settings' }).getByRole('button', { name: /Places/ }),
    ).toContainText('2');
    const decided = await (await request.get(`${SERVER}/api/places/no-place`)).json();
    expect(decided.map((entry: { spelling: { raw: string } }) => entry.spelling.raw)).toEqual([
      'Buchs',
    ]);

    await page.locator('app-rail').getByRole('link', { name: 'Digest' }).click();
    await expect(page.locator('app-attention li', { hasText: 'unrecognised' })).toContainText(
      '1 unrecognised place, 1 possible duplicate place.',
    );
  });

  test('sets the place of a spelling that was given none', async () => {
    await screen.open();
    await screen.giveNoPlace('Buchs');

    await screen.noPlaceRow('Buchs').getByRole('button', { name: 'Set the place' }).click();
    await expect(screen.option(/^No place/)).toHaveAttribute('aria-selected', 'true');
    await screen.option(/^Bern/).click();
    await expect(screen.option(/^No place/)).toHaveAttribute('aria-selected', 'false');
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.noPlace).toHaveCount(0);
    await screen.show('Bern');
    await expect(screen.detail.locator('.raw').filter({ hasText: 'Buchs' })).toHaveCount(1);
  });

  test('takes the decision off by keyboard: the spelling is unrecognised again', async ({
    page,
  }) => {
    await screen.open();
    await screen.giveNoPlace('Buchs');

    await screen.noPlaceRow('Buchs').getByRole('button', { name: 'Set the place' }).focus();
    await page.keyboard.press('Tab');
    await expect(
      screen.noPlace.getByRole('button', { name: 'Take the decision off Buchs' }),
    ).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(screen.noPlace).toHaveCount(0);
    await expect(screen.row('Buchs')).toBeVisible();
    await expect(screen.row('Buchs').getByRole('button')).toBeFocused();
    await expect(
      page.getByRole('navigation', { name: 'Settings' }).getByRole('button', { name: /Places/ }),
    ).toContainText('3');
  });

  test('says why a decision was refused and keeps the dialog and the row', async ({ page }) => {
    await page.route('**/api/places/resolve', (route) =>
      route.fulfill({
        status: 409,
        contentType: 'application/problem+json',
        body: JSON.stringify({ status: 409, detail: 'The spelling was changed meanwhile.' }),
      }),
    );
    await screen.open();
    await screen.row('Buchs').getByRole('button').click();
    await screen.option(/^No place/).click();
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.dialog).toContainText('The spelling was changed meanwhile.');
    await expect(screen.option(/^No place/)).toHaveAttribute('aria-selected', 'true');
    await screen.dialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(screen.row('Buchs')).toBeVisible();
    await expect(screen.noPlace).toHaveCount(0);
  });

  test('adds a city the server knows by another name, opens it and deletes it after a question', async ({
    page,
    request,
  }) => {
    await screen.open();
    await screen.tree.getByRole('button', { name: '+ Add a place' }).click();
    await expect(screen.dialog.getByRole('heading', { name: 'Add a place' })).toBeVisible();
    await expect(screen.dialog.getByRole('option')).toHaveCount(0);

    await screen.search().fill('Genf');
    await expect(screen.option(/^Geneva/)).toContainText('(Genf)');
    await screen.search().press('Enter');

    await expect(screen.dialog).toHaveCount(0);
    await expect(screen.line('Geneva')).toHaveClass(/is-current/);
    await expect(screen.tree.locator('.msg')).toHaveText(
      'Added Geneva, the city and its region (CH-GE).',
    );
    await expect(screen.line('Geneva').locator('.pkind')).toHaveText('city and region');
    const geneva = await storedPlace(request, 'Geneva');
    await expect(page).toHaveURL(new RegExp(`place=${geneva.place.id}$`));

    await screen.detail.getByRole('button', { name: 'Delete' }).click();
    await expect(screen.question.getByRole('heading')).toHaveText('Delete Geneva?');
    await expect(screen.question).toContainText('The city and its region (CH-GE) go together.');
    await screen.question.getByRole('button', { name: 'Delete' }).click();

    await expect(screen.tree.locator('.msg')).toHaveText('Deleted Geneva.');
    await expect(screen.line('Geneva')).toHaveCount(0);
    expect((await stored(request)).map((entry) => entry.place.name)).not.toContain('Geneva');
  });

  test('creates a district of its own in a city there is', async ({ request }) => {
    await screen.open();
    await screen.tree.getByRole('button', { name: '+ Add a place' }).click();
    await screen.search().fill('Suurstoffi');
    await screen.option(/Create “Suurstoffi”/).click();
    await screen.dialog.getByRole('button', { name: 'District' }).click();
    await screen.search().fill('Zug');
    await screen.option(/^Zug/).first().click();
    await expect(screen.dialog.locator('.dhint')).toHaveText('Adds Suurstoffi in Zug.');
    await screen.dialog.getByRole('button', { name: 'Create' }).click();

    await expect(screen.line('Suurstoffi').locator('.pkind')).toHaveText('district · Zug');
    expect((await storedPlace(request, 'Suurstoffi', 'district')).place.kind).toBe('district');
  });

  test('says what holds a place on Delete', async () => {
    await screen.open();
    await screen.show('Switzerland');
    await expect(screen.detail.locator('.bar button')).toHaveText(['Delete']);

    await screen.detail.getByRole('button', { name: 'Delete' }).click({ force: true });

    await expect(screen.detail.locator('.whynot')).toHaveText(
      'Switzerland cannot be deleted: it has places in it.',
    );
    await expect(screen.question).toHaveCount(0);
  });

  test('downloads the towns of a country again on Update', async ({ request }) => {
    await screen.open();

    await screen.towns().getByRole('button', { name: 'Update the towns of Switzerland' }).click();

    await expect(screen.towns().locator('[aria-description]')).toHaveAttribute(
      'aria-description',
      /13 200 towns of Switzerland are known, downloaded/,
      { timeout: 20_000 },
    );
    await expect
      .poll(async () => (await storedPlace(request, 'Switzerland', 'country')).towns?.state)
      .toBe('ready');
  });

  test('says why the towns of a country were not downloaded and offers Retry', async ({ page }) => {
    await page.route('**/api/places', async (route) => {
      const response = await route.fetch();
      const body = await response.json();
      for (const entry of body.places) {
        if (entry.towns) {
          entry.towns = {
            state: 'failed',
            at: '2026-11-24T09:12:00Z',
            count: null,
            reason: 'download.geonames.org did not answer',
          };
        }
      }
      await route.fulfill({ response, json: body });
    });
    await screen.open();

    await expect(screen.towns()).toContainText(
      'Its towns were not downloaded: download.geonames.org did not answer. Only its larger cities are found.',
    );
    await expect(screen.towns().getByRole('button', { name: 'Retry' })).toBeVisible();
    await expectAccessible(page, 'app-places-page');
  });

  test('offers to download the towns of a country that has none, without counting it', async ({
    page,
    request,
  }) => {
    await agentStoresSpain(request);
    await screen.open();
    const spain = screen.line('Spain');
    const nav = page.getByRole('navigation', { name: 'Settings' });
    await expect(spain.locator('.cstate')).toContainText(NOT_DOWNLOADED);
    await expect(nav.getByRole('button', { name: /Places/ })).toContainText('3');
    await expectAccessible(page, 'app-places-page');

    await spain.getByRole('button', { name: 'Download the towns of Spain' }).press('Enter');

    await expect(spain.getByRole('button', { name: 'Spain', exact: true })).toBeFocused();
    await expect(spain.getByRole('button', { name: 'Update the towns of Spain' })).toBeVisible({
      timeout: 20_000,
    });
    await expect(spain.locator('.cstate')).toContainText('towns');
    expect((await storedPlace(request, 'Spain', 'country')).towns?.state).toBe('ready');
  });

  test('merges a look-alike into the older place after a question', async ({ request }) => {
    await screen.open();
    await screen.duplicates.getByRole('button', { name: 'Merge into Cham, Zug' }).click();
    await expect(screen.question.getByRole('heading')).toHaveText('Merge Cham into Cham, Zug?');
    await expect(screen.question.getByRole('button', { name: 'Cancel' })).toBeFocused();
    await screen.question.getByRole('button', { name: 'Merge' }).click();

    await expect(screen.duplicates).toHaveCount(0);
    await expect(screen.line('Cham')).toHaveCount(1);
    const chams = (await stored(request)).filter((entry) => entry.place.name === 'Cham');
    expect(chams.map((entry) => entry.spellings.map((spelling) => spelling.raw))).toEqual([
      ['Cham', 'Cham, Switzerland'],
    ]);
  });

  test('keeps two places that only look alike', async ({ request }) => {
    await screen.open();
    await screen.duplicates.getByRole('button', { name: 'Different places' }).click();

    await expect(screen.duplicates).toHaveCount(0);
    await expect(screen.line('Cham')).toHaveCount(2);
    const pipeline = await (await request.get(`${SERVER}/api/pipeline`)).json();
    expect(pipeline.attention).toContainEqual(
      expect.objectContaining({ kind: 'places_waiting', duplicatePlaces: 0 }),
    );
  });

  test('renames a place; a change made elsewhere meanwhile is not overwritten', async ({
    request,
  }) => {
    await screen.open();
    await screen.show('Winterthur');
    await screen.detail.getByRole('button', { name: 'Rename' }).click();
    const name = screen.detail.getByRole('textbox', { name: 'Name', exact: true });
    await expect(name).toBeFocused();
    await name.fill('Winti');

    const winterthur = await storedPlace(request, 'Winterthur');
    const elsewhere = await request.patch(`${SERVER}/api/places/${winterthur.place.id}`, {
      data: { name: 'Winterthur ZH', version: winterthur.place.version },
    });
    expect(elsewhere.ok()).toBe(true);
    await screen.detail.getByRole('button', { name: 'Save' }).click();

    await expect(screen.detail.getByRole('alert')).toContainText(
      'The page shows the places as stored now; make your change again.',
    );
    await expect(screen.line('Winterthur ZH')).toBeVisible();
    await expect(name).toHaveValue('Winti');

    await screen.detail.getByRole('button', { name: 'Save' }).click();
    await expect(screen.line('Winti')).toHaveClass(/is-current/);
    await expect(screen.detail.getByRole('group', { name: /^Rename/ })).toHaveCount(0);
    expect((await stored(request)).map((entry) => entry.place.name)).toContain('Winti');
  });

  test('renames a city and its region as one line; the code is not edited', async ({ request }) => {
    await screen.open();
    await screen.show('Zug');
    await screen.detail.getByRole('button', { name: 'Rename' }).click();
    await expect(screen.detail.locator('.rncode')).toHaveText('Code CH-ZG is not edited');
    await screen.detail.getByRole('textbox', { name: 'Name', exact: true }).fill('Zoug');
    await screen.detail.getByRole('button', { name: 'Save' }).click();

    await expect(screen.line('Zoug').locator('.pkind')).toHaveText('city and region');
    const zoug = (await stored(request)).filter((entry) => entry.place.name === 'Zoug');
    expect(zoug.map((entry) => entry.place.kind).sort()).toEqual(['city', 'region']);
  });

  test('refuses a name another place has there and says so', async () => {
    await screen.open();
    await screen.show('Winterthur');
    await screen.detail.getByRole('button', { name: 'Rename' }).click();
    await screen.detail.getByRole('textbox', { name: 'Name', exact: true }).fill('Zürich');
    await screen.detail.getByRole('button', { name: 'Save' }).click();

    await expect(screen.detail.getByRole('alert')).toContainText('is already stored');
    await expect(screen.line('Winterthur')).toBeVisible();
  });

  test('moves a place and merges it into another after a question', async ({ request }) => {
    await screen.open();
    await screen
      .line('Cham')
      .filter({ has: screen.page.locator('.pkind').getByText('city', { exact: true }) })
      .getByRole('button')
      .click();
    await expect(screen.detail.locator('.bar .meta')).toContainText('city in CH,');

    await screen.detail.getByRole('button', { name: 'Move…' }).click();
    await expect(screen.dialog.getByRole('heading')).toHaveText('Move Cham into…');
    await expect(screen.dialog.getByRole('option', { name: /Create/ })).toHaveCount(0);
    await screen.option(/^Zürich/).click();
    await expect(screen.detail.locator('.bar .meta')).toContainText('city in ZH · CH,');

    await screen.detail.getByRole('button', { name: 'Merge into…' }).click();
    await expect(screen.dialog.getByRole('heading')).toHaveText('Merge Cham into…');
    await screen.option(/^Cham/).click();
    await expect(screen.question.getByRole('heading')).toHaveText('Merge Cham into Cham?');
    await screen.question.getByRole('button', { name: 'Merge' }).click();

    await expect(screen.line('Cham')).toHaveCount(1);
    await expect(screen.detail.locator('.bar .meta')).toContainText('city in ZG · CH,');
    await expect(screen.detail.locator('.raw')).toHaveText(['Cham', 'Cham, Switzerland']);
    expect((await storedPlace(request, 'Cham')).spellings).toHaveLength(2);
  });

  test('removes a spelling after a question and takes it back by hand', async ({ request }) => {
    await screen.open();
    await screen.show('Bern');
    await expect(screen.detail.locator('.raw')).toHaveText([
      'Bern',
      'Bern, Luzern und Zürich',
      'Stadt Bern',
    ]);
    await expect(screen.detail.locator('.what .meta')).toHaveText('with Luzern and Zürich');

    await screen.detail.getByRole('button', { name: 'Remove spelling Stadt Bern' }).click();
    await expect(screen.question.getByRole('heading')).toHaveText(
      'Remove the spelling “Stadt Bern”?',
    );
    await screen.question.getByRole('button', { name: 'Remove' }).click();

    await expect(screen.detail.locator('.raw')).toHaveText(['Bern', 'Bern, Luzern und Zürich']);
    const bern = await storedPlace(request, 'Bern');
    expect(bern.spellings.map((spelling) => spelling.raw)).not.toContain('Stadt Bern');
    await expect(screen.row('Stadt Bern').locator('.uplaces')).toHaveText(
      'you removed its marking',
    );

    await screen.row('Stadt Bern').getByRole('button').click();
    await screen.option(/^Bern/).click();
    await screen.dialog.getByRole('button', { name: 'Save' }).click();

    await expect(screen.row('Stadt Bern').locator('.uplaces')).toHaveText('Bern');
    await expect(screen.detail.locator('.raw')).toHaveText([
      'Bern',
      'Bern, Luzern und Zürich',
      'Stadt Bern',
    ]);
    const unresolved = await (await request.get(`${SERVER}/api/places/unresolved`)).json();
    expect(
      unresolved.map((entry: { spelling: { raw: string } }) => entry.spelling.raw),
    ).not.toContain('Stadt Bern');
  });

  test('opens the place a link names and brings it into view', async ({ page, request }) => {
    await page.setViewportSize({ width: 1440, height: 500 });
    const oerlikon = await storedPlace(request, 'Oerlikon', 'district');

    await screen.open(`?place=${oerlikon.place.id}`);

    await expect(screen.line('Oerlikon')).toHaveClass(/is-current/);
    await expect(screen.line('Oerlikon')).toBeInViewport();
    await expect(screen.detail.locator('.bar .meta')).toContainText('district in Zürich · ZH · CH');
    await expect(screen.detail.locator('.raw')).toHaveText(['Zürich-Oerlikon']);

    await screen.line('Oerlikon').getByRole('button').click();
    await expect(screen.detail).toHaveCount(0);
    await expect(page).toHaveURL(/\/settings\/places$/);
  });

  test('passes the accessibility checks: the page, an open place, its fields and the dialog', async ({
    page,
  }) => {
    await screen.open();
    await expectAccessible(page, 'app-places-page');

    await screen.show('Zürich');
    await expectAccessible(page, 'app-places-page');
    await screen.detail.getByRole('button', { name: 'Rename' }).click();
    await expectAccessible(page, 'app-places-page');
    await page.keyboard.press('Escape');

    await screen.row('Buchs').getByRole('button').click();
    await screen.option(/^Bern/).click();
    await expectAccessible(page, 'app-place-dialog');
    await screen.search().fill('Suur');
    await expectAccessible(page, 'app-place-dialog');
    await screen.option(/Create “Suur”/).click();
    await expectAccessible(page, 'app-place-dialog');
    await page.keyboard.press('Escape');
    await expect(screen.dialog).toHaveCount(0);
    await expect(screen.row('Buchs').getByRole('button')).toBeFocused();
  });

  test('the Digest says how many places wait and leads here', async ({ page }) => {
    await page.goto('/digest');
    const card = page.locator('app-attention li', { hasText: 'unrecognised' });
    await expect(card).toContainText('2 unrecognised places, 1 possible duplicate place.');

    await card.getByRole('link', { name: 'Places' }).click();

    await expect(page).toHaveURL(/\/settings\/places$/);
    await expect(page.getByRole('heading', { name: 'Places', exact: true })).toBeVisible();
  });

  test.describe('by touch at 390px', () => {
    test.use({ hasTouch: true, viewport: { width: 390, height: 844 } });

    test('a tap on Update downloads the towns, not the bubble of their count', async ({ page }) => {
      await screen.open();
      const update = screen
        .towns()
        .getByRole('button', { name: 'Update the towns of Switzerland' });
      const box = await update.boundingBox();
      const sent = page.waitForRequest(
        (request) => request.method() === 'POST' && request.url().endsWith('/towns'),
      );

      await page.touchscreen.tap(box!.x + box!.width / 2, box!.y + box!.height / 2);

      await sent;
      await expect(page.locator('.tip-bubble')).toBeHidden();
    });

    test('has a Download of the height of a touch button, without scrolling sideways', async ({
      page,
      request,
    }) => {
      await agentStoresSpain(request);
      await screen.open();
      const download = screen.towns().getByRole('button', { name: 'Download the towns of Spain' });
      await download.scrollIntoViewIfNeeded();

      expect((await download.boundingBox())!.height).toBeGreaterThanOrEqual(40);
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expect(screen.line('Spain')).toHaveScreenshot('places-townless-phone.png');
    });
  });

  test.describe('on a phone', () => {
    test.use({ viewport: { width: 390, height: 844 } });

    test('stacks the rows and does not scroll sideways', async ({ page }) => {
      await screen.open();
      await screen.show('Zürich');
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-places-page');
      await page.evaluate(() => window.scrollTo(0, 0));
      await expect(page).toHaveScreenshot('places-phone.png', {
        mask: [screen.detail.locator('.bar .meta')],
      });
    });

    test('shows the spellings given no place without scrolling sideways', async ({ page }) => {
      await screen.open();
      await screen.giveNoPlace('Buchs');

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBe(0);
      await expectAccessible(page, 'app-places-page');
      await page.mouse.move(0, 0);
      await expect(screen.noPlace).toHaveScreenshot('places-no-place-phone.png');
    });

    test('names the sources of the places at the end of the page', async ({ page }) => {
      await screen.open();
      const credits = page.locator('app-places-page .credits');
      await credits.scrollIntoViewIfNeeded();
      await expect(credits).toBeVisible();
      await expect(credits.getByRole('link', { name: 'GeoNames' })).toHaveAttribute(
        'href',
        'https://www.geonames.org',
      );
      await expect(credits).toHaveScreenshot('places-credits-phone.png');
    });

    test('the dialog fits the screen', async ({ page }) => {
      await screen.open();
      await screen.row('Zürich und/oder Mägenwil').getByRole('button').click();
      await screen.option(/^Zürich/).click();

      const box = await screen.dialog.boundingBox();
      expect(box!.x).toBeGreaterThanOrEqual(0);
      expect(box!.x + box!.width).toBeLessThanOrEqual(390);
      await expectAccessible(page, 'app-place-dialog');
    });

    test('the dialog keeps its height under the mouse', async () => {
      await screen.open();
      await screen.row('Zürich und/oder Mägenwil').getByRole('button').click();
      await screen.search().fill('Mägenw');
      await expect(screen.dialog.getByText('Not in your places yet')).toBeVisible();

      const heights = await screen.heightsWhileHovering();

      expect(heights.length).toBeGreaterThan(1);
      expect(new Set(heights).size).toBe(1);
    });
  });

  for (const theme of ['light', 'dark'] as const) {
    test.describe(`${theme} theme`, () => {
      test.use({ colorScheme: theme, viewport: { width: 1440, height: 1300 } });

      test('looks as agreed', async ({ page }) => {
        await screen.open();
        await screen.show('Zürich');
        await expect(page).toHaveScreenshot(`places-${theme}.png`, await screen.dates());
        await expectAccessible(page, 'app-places-page');

        await screen.row('Zürich und/oder Mägenwil').getByRole('button').click();
        await screen.option(/^Zürich/).click();
        await screen.search().fill('Mägenw');
        await expect(screen.dialog.getByText('Not in your places yet')).toBeVisible();
        await expect(page).toHaveScreenshot(`places-dialog-${theme}.png`, await screen.dates());
        await expectAccessible(page, 'app-place-dialog');
      });

      test('shows a country without its towns as agreed', async ({ page, request }) => {
        await agentStoresSpain(request);
        await screen.open();
        await expect(screen.line('Spain').locator('.cstate')).toContainText(NOT_DOWNLOADED);
        await expectAccessible(page, 'app-places-page');
        await expect(screen.line('Spain')).toHaveScreenshot(`places-townless-${theme}.png`);
      });

      test('shows the choice and the block of No place as agreed', async ({ page }) => {
        await screen.open();
        await screen.row('Buchs').getByRole('button').click();
        await screen.option(/^No place/).click();
        await expectAccessible(page, 'app-place-dialog');
        await expect(screen.dialog).toHaveScreenshot(`places-dialog-no-place-${theme}.png`);
        await screen.dialog.getByRole('button', { name: 'Save' }).click();

        await expect(screen.noPlaceRow('Buchs')).toBeVisible();
        await expectAccessible(page, 'app-places-page');
        await page.mouse.move(0, 0);
        await expect(screen.noPlace).toHaveScreenshot(`places-no-place-${theme}.png`);
      });
    });
  }
});
