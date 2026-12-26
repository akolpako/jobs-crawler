import { Service, signal } from '@angular/core';

/**
 * What Onboarding could not finish after the settings were written (the CV refused, the network gone): Digest shows
 * it once as a line on top until it is closed.
 */
@Service()
export class OnboardingNotice {
  readonly message = signal('');

  /** The message is about the AI settings, so it comes with a way to them. */
  readonly toAiSettings = signal(false);

  say(message: string, { toAiSettings = false } = {}): void {
    this.message.set(message);
    this.toAiSettings.set(toAiSettings);
  }

  dismiss(): void {
    this.message.set('');
  }
}
