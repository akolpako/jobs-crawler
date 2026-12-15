import { HttpTestingController, RequestMatch, TestRequest } from '@angular/common/http/testing';
import { expect } from 'vitest';
import { flushProblem } from './problem-testing';

export interface Write {
  readonly http: HttpTestingController;
  /** The request the control sends. */
  readonly request: RequestMatch;
  /** One activation of the control: a click, a keydown. */
  readonly press: () => void;
  /** Lets the screen take an answer, and answers what it reads after a refusal. */
  readonly settle: () => Promise<unknown>;
}

/**
 * Checks that a double activation sends one request, and that after a 409, a 500 and a network failure the control
 * sends again. Every step throws on no request or a second one.
 *
 * @returns the last request, still unanswered: the spec flushes its success.
 */
export async function expectOneRequestPerPress(write: Write): Promise<TestRequest> {
  const pressTwice = () => {
    write.press();
    write.press();
    return write.http.expectOne(write.request);
  };
  for (const status of [409, 500, 0] as const) {
    const request = pressTwice();
    if (status === 0) {
      request.error(new ProgressEvent('error'));
    } else if (status === 409) {
      flushProblem(request, status, 'Changed meanwhile.');
    } else {
      request.flush(null, { status, statusText: 'Internal Server Error' });
    }
    await write.settle();
  }
  return pressTwice();
}

/**
 * The controls say that their request runs: `aria-disabled` and `aria-busy`, and no `disabled`, which would drop the
 * focus.
 */
export function expectBusy(...controls: HTMLElement[]): void {
  expect(controls.map(stateOf)).toEqual(controls.map(() => BUSY));
}

/** The controls take a press: neither busy nor inactive. */
export function expectIdle(...controls: HTMLElement[]): void {
  expect(controls.map(stateOf)).toEqual(controls.map(() => IDLE));
}

interface ControlState {
  readonly disabled: boolean;
  readonly ariaDisabled: string | null;
  readonly ariaBusy: string | null;
}

const BUSY: ControlState = { disabled: false, ariaDisabled: 'true', ariaBusy: 'true' };
const IDLE: ControlState = { disabled: false, ariaDisabled: null, ariaBusy: null };

function stateOf(control: HTMLElement): ControlState {
  return {
    disabled: (control as HTMLButtonElement | HTMLInputElement).disabled,
    ariaDisabled: control.getAttribute('aria-disabled'),
    ariaBusy: control.getAttribute('aria-busy'),
  };
}
