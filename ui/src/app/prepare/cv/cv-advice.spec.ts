import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvAdvice } from '../../api/cv';
import { AdviceCall, CvAdvicePart } from './cv-advice';
import { CAN_RUN, NOT_ASKED, REVIEWED } from './test-data';
import { tipOf } from '../../shared/tip/tip-testing';

describe('CvAdvicePart', () => {
  let fixture: ComponentFixture<CvAdvicePart>;
  let element: HTMLElement;
  let starts: number;

  function render(call: AdviceCall, advice: CvAdvice = CAN_RUN, busy = false): void {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    fixture = TestBed.createComponent(CvAdvicePart);
    fixture.componentRef.setInput('call', call);
    fixture.componentRef.setInput('advice', advice);
    fixture.componentRef.setInput('busy', busy);
    starts = 0;
    fixture.componentInstance.start.subscribe(() => starts++);
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function line(): string {
    return text(element.querySelector('app-cv-line .words'));
  }

  function icon(): string {
    return tipOf(element.querySelector('app-cv-line .st')!) ?? '';
  }

  function button(): HTMLButtonElement | null {
    return element.querySelector('.foot button');
  }

  function text(el: Element | null): string {
    return el?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  it('offers the first call with its price when nothing was asked', () => {
    render(NOT_ASKED);

    expect(line()).toBe('No recommendations yet.');
    expect(icon()).toBe('Not asked');
    expect(text(button())).toBe('Get recommendations');
    expect(button()!.classList).toContain('primary');
    expect(button()!.title).toBe('About $0.04 (Settings → AI)');

    button()!.click();
    expect(starts).toBe(1);
  });

  it('signs the done recommendations with the model, the price and the day, and asks again', () => {
    render(REVIEWED);

    expect(text(element.querySelector('.foot span'))).toBe('Sonnet 5.5 · $0.04 · 6 Dec');
    expect(text(button())).toBe('Check again');
    expect(button()!.classList).not.toContain('primary');
  });

  it('signs the recommendations of the agent', () => {
    render({ ...REVIEWED, by: 'agent', model: 'claude-opus-5-5', costUsd: null });

    expect(text(element.querySelector('.foot span'))).toBe('by the agent · 6 Dec');
  });

  it('says Claude reads the CV and keeps the button inactive while it runs', () => {
    render({ ...NOT_ASKED, state: 'running' });

    expect(line()).toBe(
      'Claude is reading your CV… It takes about half a minute; you can leave the page.',
    );
    expect(button()!.disabled).toBe(true);
  });

  it('says a running call was started in another tab', () => {
    render({ ...NOT_ASKED, state: 'running' }, CAN_RUN, true);

    expect(line()).toContain('Claude is reading your CV… Started in another tab.');
  });

  it.each([
    ['interrupted', 'Interrupted', 'The server stopped during the check.', false],
    [
      'key_rejected',
      'Failed',
      'Anthropic did not accept the key. Check it in Settings → AI.',
      true,
    ],
    [
      'billing',
      'Failed',
      "Anthropic refused because of billing. Check the credit of the key's account, then Settings → AI.",
      true,
    ],
    ['unavailable', 'Failed', 'Anthropic is not available now. Try again later.', false],
    [
      'rate_limited',
      'Limited',
      'Anthropic limits the requests of this key now. Try again in a minute.',
      false,
    ],
    ['fault', 'Failed', 'The server failed during the check. Its log says why.', false],
  ])('says the call ended by %s in words and offers Try again', (reason, label, words, link) => {
    render({ ...NOT_ASKED, state: 'failed', reason: reason as AdviceCall['reason'] });

    expect(icon()).toBe(label);
    expect(line()).toBe(words);
    expect(element.querySelector('app-cv-line a') !== null).toBe(link);
    expect(text(button())).toBe('Try again');
  });

  it('leads to Settings → AI without a key and offers no button', () => {
    render(NOT_ASKED, { canRun: false, blockedBy: 'key_missing', estimateUsd: null });

    expect(line()).toBe(
      'Recommendations need an API key in Settings → AI. The checks above work without one.',
    );
    expect(element.querySelector('app-cv-line a')?.getAttribute('href')).toBe('/settings/ai');
    expect(button()).toBeNull();
  });

  it('says CV advice is off', () => {
    render(NOT_ASKED, { canRun: false, blockedBy: 'advice_off', estimateUsd: null });

    expect(line()).toBe(
      'CV advice is off in Settings → AI: the text of your CV is not sent anywhere.',
    );
    expect(button()).toBeNull();
  });

  it('says a CV without text gets no recommendations', () => {
    render(NOT_ASKED, { canRun: false, blockedBy: 'no_text', estimateUsd: null });

    expect(line()).toBe('Recommendations need the text of the CV.');
    expect(button()).toBeNull();
  });

  it('keeps the done recommendations signed once the key is gone, without a button', () => {
    render(REVIEWED, { canRun: false, blockedBy: 'key_missing', estimateUsd: null });

    expect(text(element.querySelector('.foot span'))).toBe('Sonnet 5.5 · $0.04 · 6 Dec');
    expect(button()).toBeNull();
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
