import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CvAdvice } from '../../api/cv';
import { AdviceCall, CvAdvicePart } from './cv-advice';
import { CAN_RUN, NOT_ASKED, REVIEWED } from './test-data';
import { ANTHROPIC, OPTIONS, SONNET } from '../../settings/ai/plan-testing';
import { tipOf } from '../../shared/tip/tip-testing';

const KEY_MISSING: CvAdvice = {
  canRun: false,
  blockedBy: 'key_missing',
  provider: 'anthropic',
  estimateUsd: null,
};
const BY_AGENT: CvAdvice = {
  canRun: false,
  blockedBy: 'by_agent',
  provider: 'anthropic',
  estimateUsd: null,
};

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
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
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

  function sends(): string {
    return text(element.querySelector('.sends'));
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

  it('says who gets what before the first call, its price in the bubble', () => {
    render(NOT_ASKED);

    expect(text(element)).toBe(
      'Anthropic gets your name and the text of your CV. Get recommendations',
    );
    expect(button()!.classList).toContain('primary');
    expect(tipOf(button()!)).toBe('About $0.04 (Settings → AI)');

    button()!.click();
    expect(starts).toBe(1);
  });

  it('says the call for a vacancy reads the vacancy next to the CV', () => {
    render(NOT_ASKED, CAN_RUN, false, 'vacancy');

    expect(sends()).toBe('Anthropic gets the vacancy, your name and the text of your CV.');
  });

  it('dates the done recommendations with their model and cost and asks again', () => {
    render(REVIEWED);

    expect(finished()).toBe('Checked 6 Dec · Sonnet 5.5 · $0.04');
    expect(sends()).toBe('Anthropic gets your name and the text of your CV.');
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

  it('names the provider reading the CV while it runs, the time in the bubble, and offers no button', () => {
    render({ ...NOT_ASKED, state: 'running' });

    expect(sends()).toBe('');
    expect(line()).toBe('Anthropic is reading your CV…');
    expect(icon('app-cv-line')).toBe(
      'Running: from half a minute to two minutes; you can leave the page',
    );
    expect(element.querySelector('button')).toBeNull();
  });

  it('says a running call was started in another tab', () => {
    render({ ...NOT_ASKED, state: 'running' }, CAN_RUN, true);

    expect(line()).toBe('Anthropic is reading your CV, started in another tab…');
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

    expect(sends()).toBe('Anthropic gets your name and the text of your CV.');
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

    expect(sends()).toBe('');
    expect(problem()).toBe(words);
    expect(text(fix())).toBe(button);
    expect(fix()!.getAttribute('href')).toBe('/settings/ai');
  });

  it('asks for a key in Settings → AI without a key', () => {
    render(NOT_ASKED, KEY_MISSING);

    expect(problem()).toBe('Recommendations need a key of Anthropic.');
    expect(text(fix())).toBe('Add key');
    expect(fix()!.getAttribute('href')).toBe('/settings/ai');
    expect(button()).toBeNull();
  });

  it('says the task of the CV is off and leads to turn it on', () => {
    render(NOT_ASKED, {
      canRun: false,
      blockedBy: 'advice_off',
      provider: 'anthropic',
      estimateUsd: null,
    });

    expect(problem()).toBe('“CV review” is off: your CV is not sent for it.');
    expect(text(fix())).toBe('Turn on');
  });

  it('names the task for a vacancy that is off', () => {
    render(
      NOT_ASKED,
      { canRun: false, blockedBy: 'advice_off', provider: 'anthropic', estimateUsd: null },
      false,
      'vacancy',
    );

    expect(problem()).toBe('“CV for a vacancy” is off: your CV is not sent for it.');
  });

  it('says the task has no model the key can use and leads to choose one', () => {
    render(NOT_ASKED, {
      canRun: false,
      blockedBy: 'no_model',
      provider: 'anthropic',
      estimateUsd: null,
    });

    expect(icon('app-attention')).toBe('No model');
    expect(problem()).toBe(
      '“CV review” has no model: the key of Anthropic cannot use the one set for it.',
    );
    expect(text(fix())).toBe('Choose models');
    expect(fix()!.getAttribute('href')).toBe('/settings/ai');
    expect(button()).toBeNull();
  });

  it.each(['cv', 'vacancy'] as const)(
    'claims nothing is sent for the %s where the server would refuse',
    (target) => {
      render(REVIEWED, KEY_MISSING, false, target);
      for (const blockedBy of ['key_missing', 'by_agent', 'advice_off', 'no_model'] as const) {
        for (const call of [NOT_ASKED, REVIEWED]) {
          fixture.componentRef.setInput('call', call);
          fixture.componentRef.setInput('advice', { ...KEY_MISSING, blockedBy });
          fixture.detectChanges();

          expect(sends()).toBe('');
        }
      }
    },
  );

  it('says the price of the model is not known', () => {
    render(NOT_ASKED, { ...CAN_RUN, estimateUsd: null });

    expect(tipOf(button()!)).toBe('The price of this model is not known');
  });

  it('names a model whose id is no name as its provider lists it', async () => {
    render({ ...REVIEWED, model: 'm-7' });
    TestBed.tick();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/model/options')
      .flush({
        ...OPTIONS,
        providers: [{ ...ANTHROPIC, models: [{ ...SONNET, id: 'm-7', name: 'Model Seven' }] }],
      });
    await fixture.whenStable();

    expect(finished()).toBe('Checked 6 Dec · Model Seven · $0.04');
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
    expect(problem()).toContain('run /jobs prepare in Claude Code');
  });

  it('says a CV without text gets no recommendations', () => {
    render(NOT_ASKED, {
      canRun: false,
      blockedBy: 'no_text',
      provider: 'anthropic',
      estimateUsd: null,
    });

    expect(line()).toBe('Recommendations need the text of the CV.');
    expect(element.querySelector('button')).toBeNull();
  });

  it('keeps the done recommendations dated once the key is gone, the reason under them', () => {
    render(REVIEWED, KEY_MISSING);

    expect(finished()).toBe('Checked 6 Dec · Sonnet 5.5 · $0.04');
    expect(button()).toBeNull();
    expect(problem()).toBe('Recommendations need a key of Anthropic.');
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
