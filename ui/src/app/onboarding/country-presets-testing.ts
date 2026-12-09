import { OnboardingCountry } from '../api/onboarding';

/** The preset of Switzerland as the server gives it. */
export const CH: OnboardingCountry = {
  code: 'CH',
  zone: 'Europe/Zurich',
  currency: 'CHF',
  languages: ['de', 'fr', 'it'],
  searchWords: [
    'Entwickler',
    'Softwareentwickler',
    'Informatiker',
    'développeur',
    'ingénieur logiciel',
  ],
  passWords: ['entwickler', 'ingenieur', 'ingénieur', 'développeur', 'architekt'],
  levelFailWords: ['praktik*', 'werkstudent*', 'lehrstelle', 'stagiaire', 'apprenti*'],
  firstFail: ['praktik*'],
};

/** The preset of Spain as the server gives it. */
export const ES: OnboardingCountry = {
  code: 'ES',
  zone: 'Europe/Madrid',
  currency: 'EUR',
  languages: ['es'],
  searchWords: ['desarrollador', 'programador', 'ingeniero de software', 'desarrollador backend'],
  passWords: ['desarrollador', 'programador', 'ingeniero', 'arquitecto'],
  levelFailWords: ['prácticas', 'practicas', 'becari*'],
  firstFail: ['prácticas', 'practicas'],
};

/** Both presets, in the order of the server. */
export const PRESETS: readonly OnboardingCountry[] = [CH, ES];
