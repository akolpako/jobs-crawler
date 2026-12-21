import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReviewRow } from '../../api/review';
import { company, detail, row } from '../test-data';
import { en } from '../../i18n/en';
import { ru } from '../../i18n/ru';
import { Formats } from '../../i18n/i18n';
import { reviewsText, VacancyPreview } from './vacancy-preview';

const REASONS = [
  { key: 'consulting', label: 'Consulting' },
  { key: 'other', label: 'Other' },
];

describe('VacancyPreview', () => {
  let fixture: ComponentFixture<VacancyPreview>;
  let events: string[];

  function render(inputs: Record<string, unknown> = {}, shown: ReviewRow = row()): HTMLElement {
    fixture = TestBed.createComponent(VacancyPreview);
    fixture.componentRef.setInput('row', shown);
    fixture.componentRef.setInput('list', {
      key: 'A',
      name: 'Group A',
      rule: 'Plus 1 and no minuses',
    });
    fixture.componentRef.setInput('reasons', REASONS);
    fixture.componentRef.setInput('sourceNames', { jobsch: 'jobs.ch' });
    for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
    events = [];
    const instance = fixture.componentInstance;
    instance.shortlist.subscribe(() => events.push('shortlist'));
    instance.reject.subscribe(() => events.push('reject'));
    instance.open.subscribe(() => events.push('open'));
    instance.reason.subscribe((key) => events.push('reason ' + key));
    instance.cancelled.subscribe(() => events.push('cancel'));
    instance.back.subscribe(() => events.push('back'));
    instance.watch.subscribe(() => events.push('watch'));
    instance.unwatch.subscribe(() => events.push('unwatch'));
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('shows the head with the company alone, why the group, the facts, the company and the text', () => {
    const element = render({ detail: detail(), company: company() });

    expect(element.querySelector('h3')?.textContent).toBe('Tech Lead Payments');
    expect(element.querySelector('.pane-head p')?.textContent).toBe('Halden Pay AG');
    const facts = [...element.querySelectorAll('app-fact-grid dt')].map((dt) => dt.textContent);
    expect(facts).toEqual(['Posted', 'Location', 'Language', 'Employment', 'Source']);
    expect(element.querySelector('app-fact-grid a')?.textContent?.trim()).toBe('jobs.ch');
    expect(element.querySelector('h4')?.textContent).toContain('Why Group A');
    expect([...element.querySelectorAll('app-chip')].map((chip) => chip.textContent)).toEqual([
      'Plus: Lead scope',
      'Plus: Java, Spring, Kafka',
    ]);
    expect(element.querySelector('.summary')).toBeNull();
    expect(
      [...element.querySelectorAll('section')].map(
        (section) => section.firstElementChild?.localName,
      ),
    ).toEqual(['h4', 'app-fact-grid', 'h4', 'h4']);
    expect(element.querySelector('app-company-card')?.textContent).toContain(
      'Card acquirer for Swiss merchants.',
    );
    expect(element.querySelector('app-vacancy-text li')?.textContent?.trim()).toBe('Java 21');
  });

  it('keeps the key hints out of the names of the buttons and links', () => {
    const element = render({ detail: detail(), company: company() });
    const names = [...element.querySelectorAll('.actions button, .actions a')].map((control) =>
      [...control.childNodes]
        .filter((node) => !(node instanceof Element && node.getAttribute('aria-hidden') === 'true'))
        .map((node) => node.textContent)
        .join('')
        .trim(),
    );

    expect(names).toContain('Open');
    expect(names).toContain('Reject');
    expect(names).not.toContainEqual(expect.stringMatching(/ [a-z]$/));
  });

  it('names a rule by what the text shows in the chip and quotes the rule whole in the bubble', () => {
    const element = render(
      {},
      row({
        plus: [
          {
            n: 1,
            text: 'Role scope: Lead or Staff',
            weight: 2,
            label: null,
            found: 'Senior with ownership',
          },
        ],
      }),
    );

    const chip = element.querySelector('app-chip .plus');
    expect(chip?.textContent).toBe('Plus: Senior with ownership');
    expect(chip?.getAttribute('aria-description')).toBe('Role scope: Lead or Staff');
  });

  it('names a rule by its short name in the chip when the rater found nothing', () => {
    const element = render(
      {},
      row({
        plus: [{ n: 1, text: 'Role scope: Lead or Staff', weight: 2, label: null, found: null }],
      }),
    );

    const chip = element.querySelector('app-chip .plus');
    expect(chip?.textContent).toBe('Plus: Role scope');
    expect(chip?.getAttribute('aria-description')).toBe('Role scope: Lead or Staff');
  });

  it('puts the score in the heading of Why, its breakdown in a bubble the keyboard reaches', () => {
    const score = render({}).querySelector('.why h4 app-score .score');

    expect(score?.textContent?.trim()).toBe('79');
    expect(score?.getAttribute('tabindex')).toBe('0');
    expect(score?.getAttribute('aria-description')).toContain('= 5, 79/100');
  });

  it('links the places of the Location fact and asks the page to open one', () => {
    const element = render({ placeLink: (id: string) => `/places/${id}` });
    const opened: string[] = [];
    fixture.componentInstance.openPlace.subscribe((id) => opened.push(id));

    const link = element.querySelector('app-fact-grid app-place a') as HTMLAnchorElement;
    link.click();

    expect(link.getAttribute('href')).toBe('/places/zurich');
    expect(opened).toEqual(['zurich']);
  });

  it('says the red flag of the company in the bubble of the minus Onboarding labels so', () => {
    const element = render(
      {},
      row({
        minus: [
          {
            n: 6,
            text: 'Red flags of the company: layoffs or losses',
            weight: -2,
            label: 'Company red flag',
            found: null,
          },
          {
            n: 7,
            text: 'Commute: 3 office days far from home',
            weight: -1,
            label: null,
            found: null,
          },
        ],
        redFlags: [{ fact: 'Cut 60 jobs.', source: 'https://n.example', date: '2026-03' }],
      }),
    );

    const [flag, commute] = Array.from(element.querySelectorAll('app-chip .minus'));
    expect(flag.textContent).toContain('Minus: Company red flag');
    expect(flag.getAttribute('aria-description')).toBe('Company red flag: Cut 60 jobs.');
    expect(commute.getAttribute('aria-description')).toBe('Commute: 3 office days far from home');
  });

  it('shows flags, red flags and the minuses', () => {
    const element = render(
      {},
      row({
        minus: [{ n: 6, text: 'Company red flag', weight: -2, label: null, found: null }],
        flags: [
          { key: 'applied_before', label: 'Applied here before', system: true, unclear: null },
        ],
        redFlags: [{ fact: 'Cut 60 jobs.', source: 'https://n.example', date: '2026-03' }],
      }),
    );

    expect(element.querySelector('app-chip .minus')?.textContent).toContain('Company red flag');
    expect(element.querySelector('app-chip .system')?.textContent).toContain('Applied here before');
    expect(element.querySelector('app-red-flag')?.textContent).toContain('Cut 60 jobs.');
  });

  it("shows the marks of hard rules and the agent's own words as badges explained by the rule or as the agent's words, next to the flags of the server", () => {
    const element = render(
      {},
      row({
        flags: [
          {
            key: 'office',
            label: 'Office',
            system: false,
            unclear: 'The office mode is not stated',
          },
          { key: 'other', label: 'Start date unclear', system: false, unclear: null },
          { key: 'applied_before', label: 'Applied here before', system: true, unclear: null },
        ],
      }),
    );

    expect(
      [...element.querySelectorAll('app-chip .mark')].map((chip) => [
        chip.querySelector('.sr-only')?.nextSibling?.textContent,
        chip.getAttribute('aria-description'),
      ]),
    ).toEqual([
      ['Office', 'The office mode is not stated'],
      ['Start date unclear', en.shared.marks.otherHint],
    ]);
    expect(element.querySelector('app-chip .system')?.getAttribute('aria-description')).toBe(
      en.shared.marks.systemHint,
    );
  });

  it('marks the quotes of the minuses in the text, and a minus chip shows its quote', () => {
    const shown = row({
      minus: [{ n: 2, text: 'Consulting', weight: -2, label: null, found: null }],
    });
    const element = render(
      {
        detail: detail({
          text: 'We are a consulting firm.',
          rating: {
            group: 'yellow',
            plus: [],
            minus: [2],
            summary: 'Consultancy.',
            raw: -2,
            score: 50,
            plusFound: [],
            minusFound: [],
            minusQuotes: [{ n: 2, quote: 'consulting firm' }],
          },
        }),
      },
      shown,
    );

    const mark = element.querySelector<HTMLElement>('app-vacancy-text mark.minus');
    expect(mark?.dataset['label']).toBe('Consulting');
    element.querySelector<HTMLButtonElement>('app-chip button.minus')?.click();
    expect(document.activeElement).toBe(mark);
  });

  it('leaves a minus chip plain without a quote', () => {
    const element = render(
      { detail: detail() },
      row({ minus: [{ n: 2, text: 'Consulting', weight: -2, label: null, found: null }] }),
    );

    expect(element.querySelector('app-chip button')).toBeNull();
    expect(element.querySelector('mark.minus')).toBeNull();
  });

  it("shows the agent's English translation of the text", () => {
    localStorage.clear();
    const element = render({
      detail: detail({
        text: 'Über die Rolle\n- Java 21',
        translation: {
          sourceLanguage: 'de',
          targetLanguage: 'en',
          text: 'About the role\n- Java 21',
          at: '2026-11-20T09:00:00Z',
        },
      }),
    });

    expect(element.querySelector('app-vacancy-text .text p')?.textContent).toBe('About the role');
    expect(element.querySelector('app-vacancy-text .seg')?.textContent).toContain('Original DE');
  });

  it('says the text is loading until the vacancy is read', () => {
    expect(render().querySelector('[role=status]')?.textContent).toBe('Loading…');
  });

  it('passes on the actions', () => {
    const element = render();

    element
      .querySelectorAll<HTMLButtonElement>('.actions button')
      .forEach((button) => button.click());

    expect(events).toEqual(['shortlist', 'reject', 'open']);
  });

  it('says what was decided in this visit and offers to take it back', () => {
    const element = render({
      state: { kind: 'decided', text: 'Rejected: consulting.', undo: true },
    });

    expect(element.querySelector('.decided')?.textContent).toBe('Rejected: consulting.');
    element
      .querySelectorAll<HTMLButtonElement>('.actions button')
      .forEach((button) => button.click());
    expect(events).toEqual(['back', 'open']);
  });

  it('offers no undo for a decision that cannot be taken back', () => {
    const element = render({ state: { kind: 'decided', text: 'Merged.', undo: false } });

    expect(element.querySelector('.actions')?.textContent).not.toContain('Undo');
  });

  it('sends a rejected vacancy back to Review', () => {
    const element = render({
      state: {
        kind: 'rejected',
        rejection: {
          reason: 'minus_2',
          label: 'Consulting',
          at: '2026-11-21T09:00:00Z',
          prepared: false,
        },
      },
    });

    expect(element.querySelector('.decided')?.textContent).toContain(
      'Rejected: consulting, 21 Nov.',
    );
    element.querySelector<HTMLButtonElement>('.actions .btn.primary')?.click();
    expect(events).toEqual(['back']);
  });

  it('keeps a vacancy rejected after its preparation out of Review', () => {
    const element = render({
      state: {
        kind: 'rejected',
        rejection: {
          reason: 'minus_2',
          label: 'Consulting',
          at: '2026-11-21T09:00:00Z',
          prepared: true,
        },
      },
    });

    expect(element.querySelector('.decided')?.textContent).toContain('does not go back to Review');
    expect(element.querySelector('.actions')?.textContent).not.toContain('Back to Review');
  });

  it('replaces the actions with the reason picker while rejecting', () => {
    const element = render({ rejecting: true });

    expect(element.querySelector('.actions')).toBeNull();
    element.querySelector<HTMLButtonElement>('app-reason-picker button')?.click();
    expect(events).toEqual(['reason consulting']);
  });

  it('leaves out the head, the company and the text when compact', () => {
    const element = render({ compact: true, detail: detail() });

    expect(element.querySelector('.pane-head')).toBeNull();
    expect(element.querySelector('app-company-card')).toBeNull();
    expect(element.querySelector('app-vacancy-text')).toBeNull();
    expect(element.querySelector('.actions')).not.toBeNull();
  });

  it('has no company section for a company without a brief', () => {
    const element = render({ detail: detail(), company: company({ shortBrief: null }) });

    expect(element.querySelector('app-company-card')).toBeNull();
    expect([...element.querySelectorAll('h4')].map((h) => h.textContent?.trim())).not.toContain(
      'Company',
    );
    expect(element.querySelector('app-vacancy-text')).not.toBeNull();
  });

  it('shows the badge of a watched company on a vacancy of the watch list', () => {
    const element = render({}, row({ watched: true, companyWatched: true }));

    expect(element.querySelector('.pane-head app-pill')?.textContent).toContain('Company watched');
  });

  it('shows no badge of a watched company on a vacancy off the watch list', () => {
    const element = render({}, row({ companyWatched: true }));

    expect(element.querySelector('.pane-head app-pill')).toBeNull();
  });

  it('offers Watch on an open row of a band', () => {
    const element = render({ watchAction: 'watch' });

    buttonNamed(element, 'Watch')?.click();

    expect(events).toEqual(['watch']);
  });

  it('offers Unwatch on a row the user watches', () => {
    const element = render({ watchAction: 'unwatch' }, row({ watched: true }));

    buttonNamed(element, 'Unwatch')?.click();

    expect(events).toEqual(['unwatch']);
  });

  it('offers no watch button without a watch action', () => {
    const element = render();

    expect(buttonNamed(element, 'Watch')).toBeUndefined();
    expect(buttonNamed(element, 'Unwatch')).toBeUndefined();
  });

  it('shows no badge on a vacancy the user watches', () => {
    const element = render(
      { list: { key: 'watch', name: 'Watch list', rule: 'Not yet' }, watchAction: 'unwatch' },
      row({ watched: true }),
    );

    expect(element.querySelector('.pane-head app-pill')).toBeNull();
  });

  it('marks the write buttons busy while a request on the vacancy is in flight', () => {
    const element = render({ busy: true, watchAction: 'watch' });
    const busy = [...element.querySelectorAll('.actions button')].map((button) =>
      button.getAttribute('aria-busy'),
    );

    expect(busy).toEqual(['true', null, 'true', null]);
  });
});

function buttonNamed(element: HTMLElement, name: string): HTMLButtonElement | undefined {
  return [...element.querySelectorAll<HTMLButtonElement>('.actions button')].find(
    (button) => button.textContent?.trim().replace(/\s+\S$/, '') === name,
  );
}

describe('reviewsText', () => {
  it('spells out the rating of the company', () => {
    expect(reviewsText(en, new Formats('en-GB'), company())).toBe('4.1 of 5, 86 reviews on kununu');
  });

  it('writes the rating with the decimal comma of Russian', () => {
    expect(reviewsText(ru, new Formats('ru'), company())).toBe('4,1 из 5, 86 отзывов на kununu');
  });

  it('has no line without a rating, though the company has a brief', () => {
    expect(company({ rating: null }).shortBrief).not.toBeNull();
    expect(reviewsText(en, new Formats('en-GB'), company({ rating: null }))).toBeNull();
    expect(reviewsText(en, new Formats('en-GB'), null)).toBeNull();
  });
});
