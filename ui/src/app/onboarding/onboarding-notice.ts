import { Service, signal } from '@angular/core';

/**
 * What Onboarding could not finish after the settings were written (the CV refused, the network gone): Digest shows
 * it once as a line on top until it is closed.
 */
@Service()
export class OnboardingNotice {
  readonly message = signal('');

  say(message: string): void {
    this.message.set(message);
  }

  dismiss(): void {
    this.message.set('');
  }
}
