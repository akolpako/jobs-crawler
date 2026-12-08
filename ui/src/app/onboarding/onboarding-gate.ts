import { CanMatchFn, Router } from '@angular/router';
import { inject, Service } from '@angular/core';
import { OnboardingStatus } from '../api/onboarding';
import { JobsApi } from '../api/jobs-api';

/**
 * Whether the database still waits for Onboarding (no settings), read once and kept until Onboarding ends, so a
 * change of route does not ask the server again. A failed read is not kept: the app opens as it is, and its screens
 * say that the server does not answer.
 */
@Service()
export class OnboardingGate {
  private readonly api = inject(JobsApi);
  private status: Promise<OnboardingStatus> | null = null;

  read(): Promise<OnboardingStatus> {
    this.status ??= this.api.readOnboarding().catch((error: unknown) => {
      this.status = null;
      throw error;
    });
    return this.status;
  }

  /** The settings are written (Onboarding finished or a configuration imported): the app opens from now on. */
  finished(): void {
    this.status = Promise.resolve({ needed: false, vacancies: 0 });
  }
}

async function needed(gate: OnboardingGate): Promise<boolean> {
  try {
    return (await gate.read()).needed;
  } catch {
    return false;
  }
}

/** The screens of the app: Onboarding first while there are no settings. */
export const appWhenConfigured: CanMatchFn = async () => {
  const router = inject(Router);
  return (await needed(inject(OnboardingGate))) ? router.parseUrl('/onboarding') : true;
};

/** Onboarding only while there are no settings; Digest after. */
export const onboardingWhenNeeded: CanMatchFn = async () => {
  const router = inject(Router);
  return (await needed(inject(OnboardingGate))) ? true : router.parseUrl('/digest');
};
