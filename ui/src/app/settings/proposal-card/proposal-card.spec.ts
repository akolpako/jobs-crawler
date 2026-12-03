import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RuleProposal } from '../../api/proposal';
import { STRICTER_LANGUAGE, WAITING } from '../proposal-testing';
import { ProposalCard, ProposalNote } from './proposal-card';

describe('ProposalCard', () => {
  let fixture: ComponentFixture<ProposalCard>;
  let element: HTMLElement;

  function render(
    proposal: RuleProposal,
    extra: { previous?: RuleProposal; note?: ProposalNote; acceptNote?: string } = {},
  ): void {
    fixture = TestBed.createComponent(ProposalCard);
    fixture.componentRef.setInput('proposal', proposal);
    fixture.componentRef.setInput('previous', extra.previous ?? null);
    fixture.componentRef.setInput('note', extra.note ?? null);
    fixture.componentRef.setInput(
      'acceptNote',
      extra.acceptNote ?? 'Accepting saves the title filter at once.',
    );
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function words(part: Element | null): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }
  /** The texts of the parts of `part`, one space apart, as the page shows them side by side. */
  function parts(part: Element | null | undefined): string {
    return [...(part?.children ?? [])]
      .map((child) => child.textContent?.replace(/\s+/g, ' ').trim() ?? '')
      .join(' ');
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  it('shows a waiting proposal with its evidence, what Accept does and both answers', () => {
    render(WAITING);

    expect(words(element.querySelector('h3'))).toBe('Remove “fullstack” from the pass words');
    expect(words(element.querySelector('.head small'))).toMatch(
      /^From the title audit · 2[56] Nov, \d\d:\d\d$/,
    );
    expect(words(element.querySelector('app-pill'))).toBe('Waiting');
    expect(words(element.querySelector('.count'))).toBe('21titles');
    expect(words(element.querySelector('.evidence p'))).toBe(WAITING.evidence);
    expect(words(element.querySelector('.foot .what'))).toBe(
      'Accepting saves the title filter at once.',
    );
    expect([...element.querySelectorAll('.foot button')].map(words)).toEqual(['Reject…', 'Accept']);
  });

  it('names the earlier rejection of the same change with its reason', () => {
    render(WAITING, {
      previous: {
        ...WAITING,
        id: 'p1',
        createdAt: '2026-11-20T17:05:00Z',
        evidenceCount: 9,
        status: 'rejected',
        decidedVia: 'ui',
        decidedAt: '2026-11-20T17:09:00Z',
        reason: 'Too few evaluated yet',
      },
    });

    expect(words(element.querySelector('.previous'))).toMatch(
      /^Proposed before on 2[01] Nov, \d\d:\d\d with 9 titles and rejected here: Too few evaluated yet The evidence has more than doubled since\.$/,
    );
  });

  it('emits Accept', () => {
    render(WAITING);
    const accepted = vi.fn();
    fixture.componentInstance.accepted.subscribe(accepted);

    button('Accept').click();

    expect(accepted).toHaveBeenCalledOnce();
  });

  it('asks for a reason before it rejects, and sends it trimmed', () => {
    render(WAITING);
    const rejected = vi.fn();
    fixture.componentInstance.rejected.subscribe(rejected);

    button('Reject…').click();
    fixture.detectChanges();
    expect(button('Reject').disabled).toBe(true);
    const field = element.querySelector('textarea')!;
    field.value = '  Not yet  ';
    field.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    button('Reject').click();

    expect(rejected).toHaveBeenCalledWith('Not yet');
  });

  it('closes the reason on Cancel without an answer', () => {
    render(WAITING);
    const rejected = vi.fn();
    fixture.componentInstance.rejected.subscribe(rejected);

    button('Reject…').click();
    fixture.detectChanges();
    button('Cancel').click();
    fixture.detectChanges();

    expect(element.querySelector('textarea')).toBeNull();
    expect(rejected).not.toHaveBeenCalled();
  });

  it.each([
    [
      { status: 'accepted', decidedVia: 'chat', reason: 'да', appliedTo: 4 },
      /^Accepted Accepted in the chat on .+, saved as settings version 4\. да$/,
    ],
    [
      { status: 'accepted', decidedVia: 'ui', alreadyInPlace: true },
      /^Accepted Accepted here on .+\. The rules were like this already: nothing was saved, nothing goes back to the checks\.$/,
    ],
    [
      { status: 'rejected', decidedVia: 'ui', reason: 'Not yet' },
      /^Rejected Rejected here on .+: Not yet$/,
    ],
    [{ status: 'outdated', decidedVia: 'ui' }, /^Outdated \d\d? Nov, \d\d:\d\d$/],
  ] as const)('says the answer %o in the foot', (answer, said) => {
    render({ ...WAITING, decidedAt: '2026-11-25T22:40:00Z', ...answer });

    expect(parts(element.querySelector('.foot'))).toMatch(said);
    expect(element.querySelectorAll('.foot button')).toHaveLength(0);
  });

  it('says a change of the criteria was saved as their version', () => {
    render({
      ...WAITING,
      change: STRICTER_LANGUAGE,
      status: 'accepted',
      decidedVia: 'ui',
      decidedAt: '2026-11-25T22:40:00Z',
      appliedTo: 8,
    });

    expect(parts(element.querySelector('.foot'))).toMatch(/saved as criteria version 8\.$/);
  });

  it('shows the line the answer left', () => {
    render(
      { ...WAITING, status: 'outdated', decidedVia: 'ui', decidedAt: '2026-11-25T22:40:00Z' },
      { note: { kind: 'error', text: 'Not applied: the rule changed since the proposal.' } },
    );

    expect(words(element.querySelector('.notice-error'))).toBe(
      'Not applied: the rule changed since the proposal.',
    );
  });
});
