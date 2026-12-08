import { Schemas } from './schemas';

/** Whether the database still has no settings, and how many vacancies it holds already (`GET /api/onboarding`). */
export type OnboardingStatus = Schemas['OnboardingStatusResponse'];
