import { Schemas } from './schemas';

/** Whether the database still has no settings, and how many vacancies it holds already (`GET /api/onboarding`). */
export type OnboardingStatus = Schemas['OnboardingStatusResponse'];

/** The answers of Onboarding in one write (`POST /api/onboarding`). */
export type OnboardingRequest = Schemas['OnboardingRequest'];
export type OnboardedResponse = Schemas['OnboardedResponse'];
