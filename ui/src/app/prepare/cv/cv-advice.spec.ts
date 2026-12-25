import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvAdvice } from '../../api/cv';
import { AdviceCall, CvAdvicePart } from './cv-advice';
import { CAN_RUN, NOT_ASKED, REVIEWED } from './test-data';
import { tipOf } from '../../shared/tip/tip-testing';

const KEY_MISSING: CvAdvice = { canRun: false, blockedBy: 'key_missing', estimateUsd: null };
const BY_AGENT: CvAdvice = { canRun: false, blockedBy: 'by_agent', estimateUsd: null };

describe('CvAdvicePart', () => {
  let fixture: ComponentFixture<CvAdvicePart>;
  let element: HTMLElement;
  let starts: number;

  function render(
    call: AdviceCall,
    advice: CvAdvice = CAN_RUN,
    busy = false,
    target: 'cv' | 'vacancy' = 'cv',
  ): void {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(CvAdvicePart);
    fixture.componentRef.setInput('call', call);
    fixture.componentRef.setInput('advice', advice);
    fixture.componentRef.setInput('busy', busy);
    fixture.componentRef.setInput('target', target);
    starts = 0;
    fixture.componentInstance.start.subscribe(() => starts++);
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function line(): string {
    return text(element.querySelector('app-cv-line .words'));
  }

  function icon(selector: string): string {
    return tipOf(element.querySelector(`${selector} .st`)!) ?? '';
  }

  function finished(): string {
    return text(element.querySelector('.foot > span'));
  }

  function button(): HTMLButtonElement | null {
    return element.querySelector('.foot button');
  }

  function problem(): string {
    return text(element.querySelector('app-load-problem .text, app-attention .text'));
  }

  function fix(): Element | null {
    return element.querySelector('app-load-problem .btn, app-attention .btn');
  }

  function text(el: Element | null): string {
    return el?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  it('offers the first call alone, what it reads and its price in the bubble', () => {
    render(NOT_ASKED);

    expect(text(element)).toBe('Get recommendations');
    expect(button()!.classList).toContain('primary');
    expect(tipOf(button()!)).toBe('Claude reads your CV. About $0.04 (Settings → AI)');

    button()!.click();
    expect(starts).toBe(1);
  });

  it('says the call for a vacancy reads the vacancy next to the CV', () => {
    render(NOT_ASKED, CAN_RUN, false, 'vacancy');

    expect(tipOf(button()!)).toBe(
      'Claude reads the vacancy next to your CV. About $0.04 (Settings → AI)',
    );
  });

  it('dates the done recommendations with their model and cost and asks again', () => {
    render(REVIEWED);

    expect(finished()).toBe('Checked 6 Dec · Sonnet 5.5 · $0.04');
    expect(text(button())).toBe('Check again');
    expect(button()!.classList).not.toContain('primary');
  });

  it('dates the recommendations of the agent without a model or a price', () => {
    render({ ...REVIEWED, by: 'agent', model: 'claude-opus-5-5', costUsd: null });

    expect(finished()).toBe('Checked 6 Dec · by the agent, /jobs prepare');
  });

  it('leaves out a cost the server cannot price', () => {
    render({ ...REVIEWED, model: 'claude-opus-5-5', costUsd: null });

    expect(finished()).toBe('Checked 6 Dec · Opus 5.5');
  });

  it('says Claude reads the CV while it runs, the time in the bubble, and offers no button', () => {
    render({ ...NOT_ASKED, state: 'running' });

    expect(line()).toBe('Claude is reading your CV…');
    expect(icon('app-cv-line')).toBe(
      'Running: from half a minute to two minutes; you can leave the page',
    );
    expect(element.querySelector('button')).toBeNull();
  });

  it('says a running call was started in another tab', () => {
    render({ ...NOT_ASKED, state: 'running' }, CAN_RUN, true);

    expect(line()).toBe('Claude is reading your CV, started in another tab…');
  });

  it.each([
    [
      'interrupted',
      'Interrupted',
      'Recommendations stopped: the server went down during the check.',
    ],
    ['unavailable', 'Failed', 'Recommendations stopped: Anthropic is not available now.'],
    [
      'rate_limited',
      'Limited',
      'Recommendations stopped: Anthropic limits the requests of this key.',
    ],
    ['fault', 'Failed', 'Recommendations stopped: the server failed; its log says why.'],
  ])('says the call ended by %s in one sentence and offers Try again', (reason, label, words) => {
    render({ ...NOT_ASKED, state: 'failed', reason: reason as AdviceCall['reason'] });

    expect(icon('app-load-problem')).toBe(label);
    expect(problem()).toBe(words);
    expect(text(fix())).toBe('Try again');

    (fix() as HTMLButtonElement).click();
    expect(starts).toBe(1);
  });

  it.each([
    ['key_rejected', 'Recommendations stopped: Anthropic rejected the API key.', 'Replace key'],
    ['billing', 'Recommendations stopped: Anthropic refused because of billing.', 'Check billing'],
  ])('sends a call ended by %s to its fix in Settings → AI', (reason, words, button) => {
    render({ ...NOT_ASKED, state: 'failed', reason: reason as AdviceCall['reason'] });

    expect(problem()).toBe(words);
    expect(text(fix())).toBe(button);
    expect(fix()!.getAttribute('href')).toBe('/settings/ai');
  });

  it('asks for a key in Settings → AI without a key', () => {
    render(NOT_ASKED, KEY_MISSING);

    expect(problem()).toBe('Recommendations need an API key.');
    expect(text(fix())).toBe('Add key');
    expect(fix()!.getAttribute('href')).toBe('/settings/ai');
    expect(button()).toBeNull();
  });

  it('says CV advice is off and leads to turn it on', () => {
    render(NOT_ASKED, { canRun: false, blockedBy: 'advice_off', estimateUsd: null });

    expect(problem()).toBe('CV advice is off: your CV is sent nowhere.');
    expect(text(fix())).toBe('Turn on');
  });

  it('names the command of the agent when Prepare is left to it, without a button', () => {
    render(NOT_ASKED, BY_AGENT);

    expect(problem()).toBe(
      'Your agent gives the recommendations: run /jobs prepare in Claude Code.',
    );
    expect(fix()).toBeNull();
    expect(button()).toBeNull();
  });

  it('keeps the done recommendations when Prepare is left to the agent', () => {
    render(REVIEWED, BY_AGENT);

    expect(finished()).toBe('Checked 6 Dec · Sonnet 5.5 · $0.04');
    expect(button()).toBeNull();
  });

  it('says a CV without text gets no recommendations', () => {
    render(NOT_ASKED, { canRun: false, blockedBy: 'no_text', estimateUsd: null });

    expect(line()).toBe('Recommendations need the text of the CV.');
    expect(element.querySelector('button')).toBeNull();
  });

  it('keeps the done recommendations dated once the key is gone, without a button', () => {
    render(REVIEWED, KEY_MISSING);

    expect(finished()).toBe('Checked 6 Dec · Sonnet 5.5 · $0.04');
    expect(button()).toBeNull();
    expect(element.querySelector('app-attention')).toBeNull();
  });

  it('shows the refusal of a start', () => {
    render(NOT_ASKED);
    fixture.componentRef.setInput('error', 'The CV has no text: recommendations need it.');
    fixture.detectChanges();

    expect(text(element.querySelector('[role=alert]'))).toBe(
      'The CV has no text: recommendations need it.',
    );
  });
});
