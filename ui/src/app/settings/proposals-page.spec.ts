import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CriteriaVersion } from '../api/criteria';
import { flushProblem } from '../api/problem-testing';
import { expectOneRequestPerPress } from '../api/write-testing';
import { RuleProposal } from '../api/proposal';
import { PIPELINE } from '../pipeline/test-data';
import { Confirmation } from '../shared/confirm/confirmation';
import { HEAVIER_COMMUTE, STRICTER_LANGUAGE, WAITING } from './proposal-testing';
import { ProposalsPage } from './proposals-page';
import { I18n } from '../i18n/i18n';

const CRITERIA = { version: 7 } as CriteriaVersion;
const LANGUAGE: RuleProposal = {
  ...WAITING,
  id: 'p3',
  source: 'reject_reasons',
  evidence: 'You rejected 3 vacancies for Language in 30 days.',
  evidenceCount: 3,
  change: STRICTER_LANGUAGE,
};
const COMMUTE: RuleProposal = { ...LANGUAGE, id: 'p4', change: HEAVIER_COMMUTE };
const REJECTED: RuleProposal = {
  ...WAITING,
  id: 'p1',
  status: 'rejected',
  decidedVia: 'chat',
  decidedAt: '2026-11-20T17:09:00Z',
  reason: 'Not yet',
};
const PROPOSALS = [LANGUAGE, WAITING, REJECTED];

describe('ProposalsPage', () => {
  let fixture: ComponentFixture<ProposalsPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(proposals: RuleProposal[] = PROPOSALS): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProposalsPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/criteria/reevaluation').flush({ count: 86 });
    http.expectOne('/api/rule-proposals').flush(proposals);
    http.expectOne('/api/criteria').flush(CRITERIA);
    http.expectOne('/api/pipeline').flush(PIPELINE);
    await fixture.whenStable();
  }

  afterEach(() => {
    document.documentElement.setAttribute('lang', 'en');
    http.verify();
  });

  async function turn(): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  function words(part: Element | null | undefined): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }
  /** The texts of the parts of `part`, one space apart, as the page shows them side by side. */
  function parts(part: Element | null | undefined): string {
    return [...(part?.children ?? [])]
      .map((child) => child.textContent?.replace(/\s+/g, ' ').trim() ?? '')
      .join(' ');
  }

  function card(title: string): HTMLElement {
    const found = [...element.querySelectorAll<HTMLElement>('app-proposal-card')].find(
      (one) => words(one.querySelector('h3')) === title,
    );
    if (!found) throw new Error(`No card ${title}`);
    return found;
  }

  function button(text: string, within: ParentNode = element): HTMLButtonElement {
    const found = [...within.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  function titles(): string[] {
    return [...element.querySelectorAll('app-proposal-card h3')].map(words);
  }

  /** Answers the decision and the read of the pipeline that follows it. */
  async function decided(id: string, body: unknown, stored: RuleProposal): Promise<void> {
    await turn();
    const request = http.expectOne({ method: 'POST', url: `/api/rule-proposals/${id}/decision` });
    expect(request.request.body).toEqual(body);
    request.flush(stored);
    await turn();
    http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
    http.match('/api/criteria').forEach((read) => read.flush({ version: 8 }));
    await fixture.whenStable();
  }

  it('opens on the waiting ones, every status counted', async () => {
    await open();

    expect([...element.querySelectorAll('.seg button')].map(words)).toEqual([
      'Waiting 2',
      'Accepted 0',
      'Rejected 1',
      'Outdated 0',
      'All 3',
    ]);
    expect(titles()).toEqual([
      'Change the hard rule Language',
      'Remove “fullstack” from the pass words',
    ]);
    expect(
      [...card('Change the hard rule Language').querySelectorAll('.facts > div')].map(words),
    ).toEqual(['Accept saves criteria version 8', 'Evaluated again 86 vacancies']);
    expect(words(card('Change the hard rule Language').querySelector('app-more'))).toContain(
      'Accepting saves criteria version 8: 86 evaluated vacancies go back to the checks and are evaluated again by the next /jobs evaluate.',
    );
  });

  it('reads in Russian when the interface is Russian', async () => {
    await open();

    await TestBed.inject(I18n).use('ru');
    await fixture.whenStable();

    expect([...element.querySelectorAll('.seg button')].map(words)).toEqual([
      'Ждут 2',
      'Приняты 0',
      'Отклонены 1',
      'Устарели 0',
      'Все 3',
    ]);
    expect(titles()).toEqual([
      'Изменить жёсткое правило Language',
      'Убрать «fullstack» из списка: слова пропуска',
    ]);
    expect(words(card('Изменить жёсткое правило Language').querySelector('app-more'))).toContain(
      'Принятие сохраняет версию критериев 8: оценённые вакансии вернутся к проверкам и будут оценены заново следующим /jobs evaluate, их: 86.',
    );
  });

  it('shows the answered ones under their status', async () => {
    await open();

    button('Rejected 1').click();
    await fixture.whenStable();

    expect(titles()).toEqual(['Remove “fullstack” from the pass words']);
    expect(parts(element.querySelector('.answered'))).toMatch(
      /^Rejected Rejected in the chat on .+: Not yet$/,
    );
  });

  it('accepts a title word at once and keeps the card with its line', async () => {
    await open();

    button('Accept', card('Remove “fullstack” from the pass words')).click();
    await decided(
      'p2',
      { decision: 'accepted', reason: null },
      {
        ...WAITING,
        status: 'accepted',
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
        appliedTo: 4,
      },
    );

    expect(TestBed.inject(Confirmation).question()).toBeNull();
    const accepted = card('Remove “fullstack” from the pass words');
    expect(words(accepted.querySelector('.notice-ok'))).toBe(
      'Accepted. Title filter saved as settings version 4.',
    );
    expect(words(accepted.querySelector('.answered'))).toMatch(/saved as settings version 4\.$/);
    expect(words(element.querySelector('.seg button'))).toBe('Waiting 1');
  });

  it('asks before a change of the criteria with how many vacancies go back', async () => {
    await open();

    button('Accept', card('Change the hard rule Language')).click();
    await turn();
    http.expectOne('/api/criteria/reevaluation').flush({ count: 12 });
    await turn();

    expect(TestBed.inject(Confirmation).question()).toEqual({
      title: 'Accept: change the hard rule Language?',
      text: 'Criteria version 8 is saved with this change. 12 evaluated vacancies go back to the checks and are evaluated again by the next /jobs evaluate.',
      confirm: 'Accept and evaluate again',
    });
    TestBed.inject(Confirmation).answer(true);
    await decided(
      'p3',
      { decision: 'accepted', reason: null },
      {
        ...LANGUAGE,
        status: 'accepted',
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
        appliedTo: 8,
      },
    );

    expect(words(card('Change the hard rule Language').querySelector('.notice-ok'))).toBe(
      'Accepted. Criteria version 8 is saved. 12 vacancies went back to the checks.',
    );
  });

  it('sends nothing when the question is answered with Cancel', async () => {
    await open();

    button('Accept', card('Change the hard rule Language')).click();
    await turn();
    http.expectOne('/api/criteria/reevaluation').flush({ count: 12 });
    await turn();
    TestBed.inject(Confirmation).answer(false);
    await turn();

    http.expectNone({ method: 'POST' });
    expect(card('Change the hard rule Language').querySelector('.notice-ok')).toBeNull();
  });

  it('accepts a weight at once, as it only rescores', async () => {
    await open([COMMUTE]);

    expect([...element.querySelectorAll('.facts > div')].map(words)).not.toContain(
      expect.stringMatching(/^Evaluated again/),
    );
    expect(words(element.querySelector('app-more'))).toContain(
      'Accepting saves criteria version 8. Only a weight or a label changes: scores are counted again, nothing goes back to the checks.',
    );
    button('Accept').click();
    await decided(
      'p4',
      { decision: 'accepted', reason: null },
      {
        ...COMMUTE,
        status: 'accepted',
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
        appliedTo: 8,
      },
    );

    expect(words(element.querySelector('.notice-ok'))).toBe(
      'Accepted. Criteria version 8 is saved. Only a weight or a label changed: scores are counted again.',
    );
  });

  it('says a rule changed since the proposal in a red line, the answer short', async () => {
    await open([COMMUTE]);

    button('Accept').click();
    await decided(
      'p4',
      { decision: 'accepted', reason: null },
      {
        ...COMMUTE,
        status: 'outdated',
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
      },
    );

    expect(words(element.querySelector('.notice-error'))).toBe(
      'Not applied: the minus changed since the proposal. Make the change in Criteria if you still want it.',
    );
    expect(parts(element.querySelector('.answered'))).toMatch(/^Outdated \d\d? Nov, \d\d:\d\d$/);
  });

  it('says when the rules held the change already', async () => {
    await open();

    button('Accept', card('Remove “fullstack” from the pass words')).click();
    await decided(
      'p2',
      { decision: 'accepted', reason: null },
      {
        ...WAITING,
        status: 'accepted',
        alreadyInPlace: true,
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
      },
    );

    expect(words(element.querySelector('.notice-ok'))).toBe(
      'Accepted. The rules were like this already: nothing was saved.',
    );
  });

  it.each<[string, (card: HTMLElement) => void]>([
    ['Cancel', (of) => button('Cancel', of).click()],
    [
      'Esc',
      (of) =>
        of
          .querySelector('textarea')!
          .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })),
    ],
  ])('gives the focus back to Reject… after %s', async (_, leave) => {
    await open();
    document.body.appendChild(element);
    const waiting = card('Remove “fullstack” from the pass words');
    button('Reject…', waiting).click();
    await fixture.whenStable();

    leave(waiting);
    await fixture.whenStable();

    expect(document.activeElement).toBe(button('Reject…', waiting));
    element.remove();
  });

  it('rejects with the reason typed', async () => {
    await open();
    const waiting = card('Remove “fullstack” from the pass words');

    button('Reject…', waiting).click();
    await fixture.whenStable();
    const field = waiting.querySelector('textarea')!;
    field.value = 'Not yet: the next 20 titles first';
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    button('Reject', waiting).click();
    await decided(
      'p2',
      { decision: 'rejected', reason: 'Not yet: the next 20 titles first' },
      {
        ...WAITING,
        status: 'rejected',
        decidedVia: 'ui',
        decidedAt: '2026-11-26T08:00:00Z',
        reason: 'Not yet: the next 20 titles first',
      },
    );

    expect(words(waiting.querySelector('.notice-ok'))).toBe(
      'Rejected. The agent proposes it again only when the evidence has doubled.',
    );
  });

  it('reads the proposals again when the chat answered first', async () => {
    await open();

    button('Accept', card('Remove “fullstack” from the pass words')).click();
    await turn();
    flushProblem(
      http.expectOne({ method: 'POST', url: '/api/rule-proposals/p2/decision' }),
      409,
      'Proposal p2 is accepted already',
    );
    await turn();
    http.expectOne('/api/rule-proposals').flush([
      LANGUAGE,
      {
        ...WAITING,
        status: 'accepted',
        decidedVia: 'chat',
        decidedAt: '2026-11-26T07:59:00Z',
        appliedTo: 4,
      },
      REJECTED,
    ]);
    http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
    await fixture.whenStable();

    expect(
      words(card('Remove “fullstack” from the pass words').querySelector('.notice-error')),
    ).toBe('This proposal was answered in the chat meanwhile. The page shows it as stored now.');
  });

  describe('a repeated press', () => {
    const TITLE = 'Remove “fullstack” from the pass words';
    const OTHER = 'Change the hard rule Language';
    const DECISION = { method: 'POST', url: '/api/rule-proposals/p2/decision' };
    const ACCEPTED: RuleProposal = { ...WAITING, status: 'accepted', appliedTo: 4 };

    async function settle(): Promise<void> {
      await turn();
      http.match('/api/rule-proposals').forEach((read) => read.flush(PROPOSALS));
      http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
      await fixture.whenStable();
    }

    it('sends one decision, and again after a refusal', async () => {
      await open();

      const request = await expectOneRequestPerPress({
        http,
        request: DECISION,
        press: () => button('Accept', card(TITLE)).click(),
        settle,
      });
      await turn();

      expect(button('Accept', card(TITLE)).getAttribute('aria-busy')).toBe('true');
      request.flush(ACCEPTED);
      await settle();
    });

    it('keeps the other card free and each card busy until its own answer', async () => {
      await open();

      button('Accept', card(TITLE)).click();
      button('Reject…', card(OTHER)).click();
      await turn();

      expect(button('Reject', card(OTHER)).hasAttribute('aria-disabled')).toBe(false);
      expect(button('Accept', card(TITLE)).getAttribute('aria-disabled')).toBe('true');
      http.expectOne(DECISION).flush(ACCEPTED);
      await settle();
    });

    it('asks once for a double activation and releases the card when the question is cancelled', async () => {
      await open();
      const asked = vi.spyOn(TestBed.inject(Confirmation), 'ask').mockResolvedValue(false);

      button('Accept', card(OTHER)).click();
      button('Accept', card(OTHER)).click();
      await turn();
      http.expectOne('/api/criteria/reevaluation').flush({ count: 86 });
      await settle();

      expect(asked).toHaveBeenCalledTimes(1);
      expect(button('Accept', card(OTHER)).hasAttribute('aria-disabled')).toBe(false);
    });
  });

  describe('writes of two cards', () => {
    const TITLE = 'Remove “fullstack” from the pass words';
    const OTHER = 'Change the minus Commute';
    const DECISION = '/api/rule-proposals';
    const ANSWERS = { decidedVia: 'ui', decidedAt: '2026-11-26T08:00:00Z' } as const;
    const ACCEPTED: Record<string, RuleProposal> = {
      p2: { ...WAITING, ...ANSWERS, status: 'accepted', appliedTo: 4 },
      p4: { ...COMMUTE, ...ANSWERS, status: 'accepted', appliedTo: 8 },
    };
    const accept = (title: string) => button('Accept', card(title));

    async function answered(): Promise<void> {
      await turn();
      http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
      http.match('/api/criteria').forEach((read) => read.flush({ version: 8 }));
      await turn();
    }

    it.each<[string, string, string, string]>([
      [TITLE, 'p2', OTHER, 'p4'],
      [OTHER, 'p4', TITLE, 'p2'],
    ])('keeps “%s” protected after the other card is answered', async (title, id, other, first) => {
      await open([COMMUTE, WAITING]);
      accept(title).click();
      accept(other).click();
      const later = http.expectOne(`${DECISION}/${id}/decision`);
      http.expectOne(`${DECISION}/${first}/decision`).flush(ACCEPTED[first]);
      await answered();

      accept(title).click();
      button('Reject…', card(title)).click();
      TestBed.tick();

      expect(accept(title).getAttribute('aria-disabled')).toBe('true');
      expect(button('Reject…', card(title)).getAttribute('aria-disabled')).toBe('true');
      expect(card(title).querySelector('textarea')).toBeNull();
      http.expectNone(`${DECISION}/${id}/decision`);
      later.flush(ACCEPTED[id]);
      await answered();
    });

    it('sends one rejection, and again after a refusal, the reason kept', async () => {
      await open();
      button('Reject…', card(TITLE)).click();
      await fixture.whenStable();
      const field = card(TITLE).querySelector('textarea')!;
      field.value = 'Not yet';
      field.dispatchEvent(new Event('input'));
      await fixture.whenStable();

      const request = await expectOneRequestPerPress({
        http,
        request: { url: `${DECISION}/p2/decision` },
        press: () => button('Reject', card(TITLE)).click(),
        settle: async () => {
          await answered();
          await fixture.whenStable();
          const reload = card(TITLE).querySelector<HTMLButtonElement>('app-save-conflict button');
          if (!reload) return;
          reload.click();
          http.expectOne(DECISION).flush(PROPOSALS);
          await turn();
          await fixture.whenStable();
        },
      });

      expect(request.request.body).toEqual({ decision: 'rejected', reason: 'Not yet' });
      request.flush({ ...WAITING, ...ANSWERS, status: 'rejected', reason: 'Not yet' });
      await answered();
    });

    it('holds a refused card until the proposals are read again', async () => {
      await open();
      accept(TITLE).click();
      flushProblem(
        http.expectOne(`${DECISION}/p2/decision`),
        409,
        'Proposal p2 is accepted already',
      );
      await answered();

      accept(TITLE).click();

      expect(accept(TITLE).getAttribute('aria-busy')).toBe('true');
      http.expectNone(`${DECISION}/p2/decision`);
      http.expectOne(DECISION).flush([LANGUAGE, ACCEPTED['p2'], REJECTED]);
      await answered();
      expect(() => accept(TITLE)).toThrow();
    });

    it('keeps an answered card answered when the read for another card is older', async () => {
      await open([COMMUTE, WAITING]);
      accept(TITLE).click();
      flushProblem(
        http.expectOne(`${DECISION}/p2/decision`),
        409,
        'Proposal p2 is accepted already',
      );
      await answered();
      const read = http.expectOne(DECISION);
      accept(OTHER).click();
      http.expectOne(`${DECISION}/p4/decision`).flush(ACCEPTED['p4']);
      await answered();

      read.flush([COMMUTE, ACCEPTED['p2']]);
      await answered();

      expect(() => accept(OTHER)).toThrow();
      expect(words(card(OTHER).querySelector('.answered'))).toContain('Accepted');
    });
  });

  describe('a rejection refused as the proposal changed meanwhile', () => {
    const TITLE = 'Remove “fullstack” from the pass words';
    const REASON = 'Not yet: the next 20 titles first';
    const field = () => card(TITLE).querySelector('textarea')!;

    async function refused(proposals: RuleProposal[] = PROPOSALS): Promise<void> {
      await open(proposals);
      button('Reject…', card(TITLE)).click();
      await fixture.whenStable();
      field().value = REASON;
      field().dispatchEvent(new Event('input'));
      await fixture.whenStable();
      button('Reject', card(TITLE)).click();
      await turn();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/rule-proposals/p2/decision' }),
        409,
        'Proposal p2 is accepted already',
      );
      await turn();
      http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
      await fixture.whenStable();
    }

    async function read(stored: RuleProposal): Promise<void> {
      button('Reload and keep my changes', card(TITLE)).click();
      await turn();
      http.expectOne('/api/rule-proposals').flush([LANGUAGE, stored, REJECTED]);
      await turn();
      await fixture.whenStable();
    }

    it('keeps the reason and the refusal while another proposal is answered', async () => {
      await refused([COMMUTE, WAITING]);

      button('Accept', card('Change the minus Commute')).click();
      await decided(
        'p4',
        { decision: 'accepted', reason: null },
        {
          ...COMMUTE,
          status: 'accepted',
          decidedVia: 'ui',
          decidedAt: '2026-11-26T08:00:00Z',
          appliedTo: 8,
        },
      );

      expect(field().value).toBe(REASON);
      expect(card(TITLE).querySelector('app-save-conflict')).not.toBeNull();
    });

    it('keeps the card and the reason when another refused answer reads the list again', async () => {
      await refused([COMMUTE, WAITING]);

      button('Accept', card('Change the minus Commute')).click();
      await turn();
      flushProblem(
        http.expectOne({ method: 'POST', url: '/api/rule-proposals/p4/decision' }),
        409,
        'Proposal p4 is rejected already',
      );
      await turn();
      http
        .expectOne('/api/rule-proposals')
        .flush([COMMUTE, { ...WAITING, status: 'accepted', decidedVia: 'chat', appliedTo: 4 }]);
      http.match('/api/pipeline').forEach((read) => read.flush(PIPELINE));
      await fixture.whenStable();

      expect(field().value).toBe(REASON);
      expect(card(TITLE).querySelector('app-save-conflict')).not.toBeNull();
    });

    it('keeps the reason in its field and holds Reject', async () => {
      await refused();

      expect(words(card(TITLE).querySelector('app-save-conflict'))).toContain(
        'This proposal changed meanwhile',
      );
      expect(field().value).toBe(REASON);
      expect(button('Reject', card(TITLE)).disabled).toBe(true);
    });

    it('offers Reject again with the reason while the proposal still waits', async () => {
      await refused();

      await read(WAITING);

      expect(card(TITLE).querySelector('app-save-conflict')).toBeNull();
      expect(field().value).toBe(REASON);
      expect(button('Reject', card(TITLE)).disabled).toBe(false);
    });

    it('leaves the reason to copy once the proposal is answered', async () => {
      await refused();

      await read({
        ...WAITING,
        status: 'accepted',
        decidedVia: 'chat',
        decidedAt: '2026-11-26T07:59:00Z',
        appliedTo: 4,
      });

      expect(words(card(TITLE).querySelector('.notice-error'))).toContain(
        'your reason was not saved',
      );
      expect(field().value).toBe(REASON);
      expect(field().readOnly).toBe(true);
      expect(() => button('Reject', card(TITLE))).toThrow();

      button('Cancel', card(TITLE)).click();
      await fixture.whenStable();
      expect(card(TITLE).querySelector('textarea')).toBeNull();
    });
  });

  it('says why the proposals could not be read and reads them again on Retry', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProposalsPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/criteria/reevaluation').flush({ count: 86 });
    http.expectOne('/api/rule-proposals').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne('/api/criteria').flush(CRITERIA);
    http.expectOne('/api/pipeline').flush(PIPELINE);
    await fixture.whenStable();

    expect(words(element.querySelector('app-load-problem .text'))).toBe(
      'The server failed; its log says why.',
    );
    expect(element.querySelector('app-toolbar')).toBeNull();

    button('Retry').click();
    TestBed.tick();
    http.expectOne('/api/rule-proposals').flush(PROPOSALS);
    await fixture.whenStable();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(titles()).toHaveLength(2);
  });

  it('says when no proposal waits and shows all on request', async () => {
    await open([REJECTED]);

    expect(words(element.querySelector('app-empty-state h3'))).toBe('No proposals wait');
    button('Show all').click();
    await fixture.whenStable();

    expect(titles()).toEqual(['Remove “fullstack” from the pass words']);
  });
});
