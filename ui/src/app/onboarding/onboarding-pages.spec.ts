import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PAGE_LOAD } from '../routing/stale-build';
import { AnswersSnapshot } from './onboarding-answers';
import { OnboardingCountry } from '../api/onboarding';
import { de } from '../i18n/de';
import { ru } from '../i18n/ru';
import { DRAFT_KEY, DRAFT_V1_KEY, readDraft } from './onboarding-draft';
import { CH, PRESETS } from './country-presets-testing';
import { OnboardingPage } from './onboarding-page';

@Component({ template: '' })
class Blank {}

const SITES = [
  { id: 'a', adapter: true, countries: [] },
  { id: 'b', adapter: true, countries: ['CH'] },
  { id: 'c', adapter: false, countries: [] },
];

describe('OnboardingPage, pages 3 to 6', () => {
  let fixture: ComponentFixture<OnboardingPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    await fixture.whenStable();
  }

  async function openOn(
    page: number,
    answers: Partial<AnswersSnapshot> | null = null,
    sources: (request: TestRequest) => void = (r) => r.flush(SITES),
    presets: readonly OnboardingCountry[] = PRESETS,
  ) {
    const stored = answers && {
      keywords: ['developer', 'java', 'spring boot'],
      ownKeywords: [],
      passOff: [],
      passPicked: [],
      ownPass: [],
      fail: ['junior', 'praktik*'],
      ownFail: [],
      rules: null,
      points: null,
      notes: null,
      ...answers,
    };
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({
        version: 2,
        page,
        reached: page,
        language: 'en',
        countries: ['CH'],
        answers: stored,
      }),
    );
    await start(page, sources, presets);
  }

  async function start(
    page: number,
    sources: (request: TestRequest) => void = (r) => r.flush(SITES),
    presets: readonly OnboardingCountry[] = PRESETS,
  ) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter([{ path: '**', component: Blank }]),
        { provide: PAGE_LOAD, useValue: () => undefined },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OnboardingPage);
    element = fixture.nativeElement;
    http.expectOne('/api/onboarding').flush({ needed: true, vacancies: 0 });
    TestBed.tick();
    http.expectOne('/api/onboarding/countries').flush(presets);
    TestBed.tick();
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    if (page === 3) sources(http.expectOne('/api/sources'));
    await turn();
  }

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  const text = (part: Element | null | undefined) =>
    part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const why = () => element.querySelector('.foot .primary')!.getAttribute('aria-description') ?? '';
  const skipNote = () =>
    element.querySelector('.foot .link')?.getAttribute('aria-description') ?? '';
  const next = () => [...element.querySelectorAll<HTMLButtonElement>('.foot .primary')][0];
  const chip = (word: string) =>
    [...element.querySelectorAll<HTMLButtonElement>('app-chip-picker button')].find(
      (b) => text(b) === word,
    )!;
  const field = (i = 0) =>
    element.querySelectorAll<HTMLInputElement>('app-word-list input.field')[i];

  async function click(target: HTMLElement): Promise<void> {
    target.click();
    await turn();
  }

  async function type(input: HTMLInputElement, value: string): Promise<void> {
    input.value = value;
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    await turn();
  }

  describe('page 3', () => {
    async function openSearch(answers: Partial<AnswersSnapshot> | null = null) {
      await openOn(3, answers);
    }
    const count = () => text(element.querySelector('.count'));

    it('counts the searches on the sites with an adapter and rewrites only the numbers', async () => {
      await openSearch();

      expect(count()).toContain('Searches per collection in 2 sources6');
      await click(chip('kotlin'));

      expect(chip('kotlin').getAttribute('aria-pressed')).toBe('true');
      expect(count()).toContain('Searches per collection in 2 sources8');
      expect(next().getAttribute('aria-disabled')).toBe(null);
    });

    it('counts per site when the sources cannot be read', async () => {
      await openOn(3, null, (r) => r.flush(null, { status: 503, statusText: 'Down' }));

      expect(count()).toContain('Searches per collection in each source3');
    });

    it('blocks without a word', async () => {
      await openSearch({ keywords: [] });

      expect(why()).toBe('Choose at least one word.');
      expect(next().getAttribute('aria-disabled')).toBe('true');
    });

    it('lets one word pass', async () => {
      await openSearch({ keywords: ['java'] });

      expect(why()).toBe('');
      expect(next().getAttribute('aria-disabled')).toBe(null);
    });

    it('warns from eight words without blocking', async () => {
      await openSearch({ keywords: ['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'] });

      expect(element.querySelector('.count')?.classList).toContain('much');
      expect(next().getAttribute('aria-disabled')).toBe(null);
    });

    it('refuses a word over 80 characters in the field and in the foot', async () => {
      await openSearch();
      await type(field(), 'x'.repeat(94));

      expect(text(element.querySelector('app-word-list .why'))).toBe(
        'A word longer than 80 characters: 94. Shorten it.',
      );
      expect(field().getAttribute('aria-invalid')).toBe('true');
      expect(why()).toBe('A word longer than 80 characters.');
    });

    it('adds an own word as a tag, chooses an offered one instead and stores the draft', async () => {
      await openSearch();
      await type(field(), 'rust');
      await type(field(), 'Kotlin');

      expect([...element.querySelectorAll('.own .tag')].map(text)).toEqual(['rust']);
      expect(chip('kotlin').getAttribute('aria-pressed')).toBe('true');
      expect(readDraft(localStorage)?.answers?.keywords).toEqual([
        'developer',
        'java',
        'spring boot',
        'rust',
        'kotlin',
      ]);
    });
  });

  describe('page 4', () => {
    const verdicts = () => [...element.querySelectorAll('.try .why')].map(text);

    it('starts from the search words, all chosen, and shows what happens to three titles', async () => {
      await openOn(4);

      const group = element.querySelector('app-chip-picker');
      expect(text(group)).toBe('From the search words developer java spring boot');
      expect(verdicts()).toEqual(['Passed', 'Filtered', 'Filtered: no pass word']);
    });

    it('keeps the second cloud of pass words folded until one of its words is chosen', async () => {
      await openOn(4);
      const fold = () => element.querySelector<HTMLDetailsElement>('section.need details.fold')!;

      expect(text(fold().querySelector('summary'))).toBe('More words');
      expect(fold().open).toBe(false);
      await type(field(0), 'Engineer');

      expect(fold().open).toBe(true);
      expect(chip('engineer').getAttribute('aria-pressed')).toBe('true');
    });

    it('shows a word of the English list and of the preset once', async () => {
      const repeating = {
        ...CH,
        passWords: ['Engineer', ...CH.passWords],
        levelFailWords: ['Junior', ...CH.levelFailWords],
      };
      await openOn(4, {}, undefined, [repeating]);

      const chips = [...element.querySelectorAll('app-chip-picker button')].map((b) =>
        text(b).toLowerCase(),
      );
      expect(chips.filter((w) => w === 'engineer')).toHaveLength(1);
      expect(chips.filter((w) => w === 'junior')).toHaveLength(1);
    });

    it('chooses the first stop word of the country for a draft of one country without answers', async () => {
      localStorage.setItem(
        DRAFT_V1_KEY,
        JSON.stringify({
          version: 1,
          page: 4,
          reached: 4,
          language: 'en',
          country: 'CH',
          answers: null,
        }),
      );
      await start(4);

      expect(chip('praktik*').getAttribute('aria-pressed')).toBe('true');
    });

    it('blocks without a required word', async () => {
      await openOn(4, { keywords: [] });

      expect(why()).toBe('Add at least one pass word.');
    });

    it('draws a word in both lists in amber and names it: the conflict', async () => {
      await openOn(4);
      await type(field(1), 'developer');

      expect(chip('developer').classList).toContain('warned');
      expect(text(element.querySelector('.clash'))).toBe(
        '“developer” is in both lists: it counts as a fail word.',
      );
      expect(verdicts()).toEqual(['Filtered', 'Filtered', 'Filtered: no pass word']);
    });

    it('refuses a star inside a word', async () => {
      await openOn(4);
      await type(field(1), 'pr*ktikum');

      expect(why()).toBe('The asterisk stands only at the end of a word.');
    });

    it('takes a search word out with a click', async () => {
      await openOn(4);
      await click(chip('developer'));
      await click(chip('java'));
      await click(chip('spring boot'));

      expect(why()).toBe('Add at least one pass word.');
    });
  });

  describe('page 5', () => {
    const rows = () => [...element.querySelectorAll('app-hard-rule-row')];
    const switchOf = (i: number) => rows()[i].querySelector<HTMLInputElement>('[role=switch]')!;

    it('offers the rules with "Пропустить" while they are as proposed', async () => {
      await openOn(5);

      expect(rows().map((r) => text(r.querySelector('.name')))).toEqual([
        'Level',
        'Languages',
        'Country',
        'Employment',
        'Agency',
        'Office',
        'Role',
        'Domain',
      ]);
      expect(skipNote()).toBe('The default rules stay.');
      await click(switchOf(2));

      expect(why()).toBe('');
      expect(rows()[2].querySelector('.rule')?.classList).toContain('off');
    });

    it('warns when every rule is off', async () => {
      await openOn(5);
      for (const i of [0, 1, 2, 3, 4]) await click(switchOf(i));

      expect(element.querySelector('.warn')?.classList).not.toContain('quiet');
      expect(text(element.querySelector('.warn'))).toContain('Without rules nothing is filtered');
    });

    it('blocks Role on without its text and shows why in its row', async () => {
      await openOn(5);
      await click(switchOf(6));
      await click(rows()[6].querySelector<HTMLButtonElement>('.line')!);

      expect(why()).toBe('“Role”: write what to filter, or switch it off.');
      expect(rows()[6].querySelector('.rule')?.classList).toContain('bad');
      expect(text(rows()[6].querySelector('.msg'))).toBe(
        'Write what to filter, or switch the rule off.',
      );
    });

    it('turns Level off when no level is left', async () => {
      await openOn(5);
      await click(rows()[0].querySelector<HTMLButtonElement>('.line')!);
      await click(chip('Senior'));
      await click(chip('Lead'));

      expect(switchOf(0).checked).toBe(false);
    });

    it('brings back the default levels when Level is switched on with none', async () => {
      await openOn(5);
      await click(rows()[0].querySelector<HTMLButtonElement>('.line')!);
      await click(chip('Senior'));
      await click(chip('Lead'));
      await click(switchOf(0));

      expect(switchOf(0).checked).toBe(true);
      expect(chip('Senior').getAttribute('aria-pressed')).toBe('true');
      expect(chip('Lead').getAttribute('aria-pressed')).toBe('true');
    });

    it('opens an own rule and shows what it lacks once left: own', async () => {
      await openOn(5);
      await click(element.querySelector<HTMLButtonElement>('.plus')!);

      const own = rows()[8];
      expect(why()).toBe('Own rule: write what to filter.');
      expect(own.querySelector('.rule')?.classList).not.toContain('bad');
      await click(own.querySelector<HTMLButtonElement>('.acts .btn')!);

      expect(rows()[8].querySelector('.rule')?.classList).toContain('bad');
    });

    it('marks a rule and takes the mark back', async () => {
      await openOn(5);
      await click(rows()[2].querySelector<HTMLButtonElement>('.line')!);
      await click(rows()[2].querySelector<HTMLButtonElement>('.more')!);

      expect(rows()[2].querySelector<HTMLInputElement>('#rg-2')).not.toBeNull();
      await click(rows()[2].querySelector<HTMLButtonElement>('.more')!);
      expect(rows()[2].querySelector('#rg-2')).toBeNull();
    });
  });

  describe('page 6', () => {
    const live = () => text(element.querySelector('.live'));
    const row = (short: string) =>
      [...element.querySelectorAll('app-point-row')].find(
        (r) => r.querySelector('[role=switch]')?.getAttribute('aria-label') === short,
      )!;

    it('scores two invented vacancies: 80 and 70 by default', async () => {
      await openOn(6);

      expect([...element.querySelectorAll('.live p')].map((p) => text(p))).toEqual([
        'All pluses and the minus “Consulting”80',
        'Half of the pluses, no minus70',
      ]);
      expect(skipNote()).toBe('The default pluses and minuses stay.');
    });

    it('rewrites the score when a minus is switched off or a weight changes', async () => {
      await openOn(6);
      await click(row('Consulting').querySelector<HTMLInputElement>('[role=switch]')!);

      expect(live()).toContain('All pluses and the minus “Company red flag”');
      await click(row('Product').querySelector<HTMLButtonElement>('button[aria-label=More]')!);

      expect(text(row('Product').querySelector('output'))).toBe('2');
      expect(live()).toContain('78');
      expect(why()).toBe('');
    });

    it('stops at the end of the weights', async () => {
      await openOn(6);
      const less = row('Product').querySelector<HTMLButtonElement>('button[aria-label=Less]')!;
      await click(less);

      expect(less.getAttribute('aria-disabled')).toBe('true');
      expect(text(row('Product').querySelector('output'))).toBe('1');
    });

    it('needs a point and says so in the panel: empty', async () => {
      await openOn(6);
      for (const r of element.querySelectorAll<HTMLInputElement>('app-point-row [role=switch]')) {
        if (r.checked) await click(r);
      }

      expect(live()).toBe('No score.');
      expect(why()).toBe('At least one plus or minus is needed.');
    });

    it('blocks a salary point on without a sum', async () => {
      await openOn(6);
      await click(row('Salary range').querySelector<HTMLInputElement>('[role=switch]')!);

      expect(why()).toBe('Write the sum or switch the point off.');
      expect(row('Salary range').querySelector('.item')?.classList).toContain('bad');
    });
  });

  describe('several countries', () => {
    const tile = (code: string) =>
      [...element.querySelectorAll<HTMLButtonElement>('app-country-step .country')].find((b) =>
        text(b).endsWith(code),
      )!;
    const group = (label: string) =>
      [...element.querySelectorAll('app-chip-picker')].find((g) =>
        text(g.querySelector('.label')).startsWith(label),
      );
    const chosen = (picker: Element | undefined) =>
      [...(picker?.querySelectorAll('[aria-pressed=true]') ?? [])].map((b) => text(b));
    const offered = (picker: Element | undefined) =>
      [...(picker?.querySelectorAll('button') ?? [])].map((b) => text(b));

    async function choose(...codes: string[]): Promise<void> {
      await openOn(2, {});
      for (const code of codes) await click(tile(code));
    }

    async function toPage(page: number): Promise<void> {
      next().click();
      TestBed.tick();
      http.expectOne('/api/sources').flush(SITES);
      await turn();
      for (let at = 3; at < page; at++) await click(next());
    }

    it('offers the search words of both countries in one group named by their languages', async () => {
      await choose('ES');
      await toPage(3);

      const local = group('In German, French, Italian, and Spanish');
      expect(offered(local)).toEqual([
        'Entwickler',
        'Softwareentwickler',
        'Informatiker',
        'développeur',
        'ingénieur logiciel',
        'desarrollador',
        'programador',
        'ingeniero de software',
        'desarrollador backend',
      ]);
      expect(chosen(local)).toEqual([]);
    });

    it('counts a site of the whole world once per country', async () => {
      await choose('ES');
      await toPage(3);

      expect(text(element.querySelector('.count'))).toContain(
        'Searches per collection in 2 sources9',
      );
    });

    it('chooses the first stop words of the country added', async () => {
      await choose('ES');
      await toPage(4);

      expect(chosen(group('Level'))).toEqual(['junior', 'praktik*', 'prácticas', 'practicas']);
    });

    describe('the sum of a salary point', () => {
      const sum = () => element.querySelector<HTMLInputElement>('app-point-row .sum')!;

      async function openSalaryTarget(...codes: string[]): Promise<void> {
        await choose(...codes);
        await toPage(6);
        const row = sum().closest('app-point-row')!;
        await click(row.querySelector<HTMLInputElement>('[role=switch]')!);
      }

      it('lets Next go with one sum in the one currency', async () => {
        await openSalaryTarget();
        expect(next().getAttribute('aria-disabled')).toBe('true');

        await type(sum(), '120000');

        expect(next().getAttribute('aria-disabled')).toBe(null);
        expect(sum().getAttribute('inputmode')).toBe('numeric');
      });

      it('lets Next go with a sum in each of two currencies, typed with letters', async () => {
        await openSalaryTarget('ES');

        await type(sum(), '120000 CHF, 90000 EUR');

        expect(next().getAttribute('aria-disabled')).toBe(null);
        expect(sum().getAttribute('aria-invalid')).toBeNull();
        expect(sum().getAttribute('inputmode')).toBe('text');
      });

      it.each(['120000 CHF', '120000, 90000', '120000 CHF, 90000 EUR,'])(
        'keeps Next inactive with the sums "%s" in two currencies',
        async (typed) => {
          await openSalaryTarget('ES');

          await type(sum(), typed);

          expect(next().getAttribute('aria-disabled')).toBe('true');
          expect(why()).toBe('Write the sum or switch the point off.');
          expect(sum().getAttribute('aria-invalid')).toBe('true');
        },
      );
    });

    it('offers English and the languages of both, the first of each chosen, and names both countries', async () => {
      await choose('ES');
      await toPage(5);
      const rows = () => [...element.querySelectorAll('app-hard-rule-row')];
      await click(rows()[1].querySelector<HTMLButtonElement>('.line')!);

      const languages = rows()[1].querySelector('app-chip-picker') ?? undefined;
      expect(offered(languages)).toEqual(['English', 'Deutsch', 'Français', 'Italiano', 'Español']);
      expect(chosen(languages)).toEqual(['English', 'Deutsch', 'Español']);
      expect(text(rows()[2].querySelector('.line'))).toContain(
        'the employer or the office is outside Switzerland and Spain',
      );
    });

    it('takes the Spanish words out of the choice when Spain goes, but not the typed ones', async () => {
      await openOn(2, {
        keywords: ['developer', 'desarrollador', 'programador'],
        ownKeywords: ['programador'],
      });
      await click(tile('ES'));
      await click(tile('ES'));

      expect(readDraft(localStorage)?.countries).toEqual(['CH']);
      expect(readDraft(localStorage)?.answers?.keywords).toEqual(['developer', 'programador']);
      expect(readDraft(localStorage)?.answers?.fail).toEqual(['junior', 'praktik*']);
    });

    it('names the currencies of the countries under each sum field', async () => {
      await choose('ES');
      await toPage(6);

      const sums = [...element.querySelectorAll<HTMLInputElement>('app-point-row .sum')];
      expect(sums.map((s) => s.placeholder)).toEqual(['target per year', 'minimum per year']);
      expect(
        sums.map((s) => text(element.querySelector(`#${s.getAttribute('aria-describedby')}`))),
      ).toEqual(['in each currency: CHF, EUR', 'in each currency: CHF, EUR']);
    });

    it('writes the one currency of the countries into the sum field alone', async () => {
      await choose();
      await toPage(6);

      const sum = element.querySelector<HTMLInputElement>('app-point-row .sum');
      expect(sum?.placeholder).toBe('target per year, CHF');
      expect(sum?.getAttribute('aria-describedby')).toBeNull();
    });
  });

  describe('texts in Russian and German', () => {
    it('asks for the sum in each currency', () => {
      expect(ru.onboarding.points.inEach(['CHF', 'EUR'])).toBe('в каждой валюте: CHF, EUR');
      expect(de.onboarding.points.inEach(['CHF', 'EUR'])).toBe('in jeder Währung: CHF, EUR');
    });

    it('names the words of the countries by their local languages in Russian', () => {
      expect(ru.onboarding.search.local(['немецком', 'испанском'])).toBe(
        'На местных языках: немецком и испанском',
      );
    });
  });
});
