import { computed, DOCUMENT, inject, Service, signal } from '@angular/core';
import { Catalog, en } from './en';
import { Formats } from './formats';
import { isLanguage, Language, LOCALES } from './language';

export { Formats } from './formats';

/** English is in the main bundle; Russian and German are chunks of their own, loaded only by who picks them. */
const CATALOGS: Readonly<Record<Language, () => Promise<Catalog>>> = {
  en: () => Promise.resolve(en),
  ru: () => import('./ru').then((m) => m.ru),
  de: () => import('./de').then((m) => m.de),
};

/**
 * The language of the interface: its catalog and formats as signals, so a change redraws the app without a reload.
 * The app starts in the language of the settings, English without them or when the server does not answer.
 */
@Service()
export class I18n {
  private readonly document = inject(DOCUMENT);
  private readonly current = signal<{ language: Language; catalog: Catalog }>({
    language: 'en',
    catalog: en,
  });

  readonly language = computed(() => this.current().language);
  /** The texts of the language. */
  readonly t = computed(() => this.current().catalog);
  readonly formats = computed(() => new Formats(LOCALES[this.language()]));

  /** Switches to the language of the settings as read; English when they fail (404 without settings, no answer). */
  async follow(settings: Promise<{ readonly language?: unknown }>): Promise<void> {
    let language: Language = 'en';
    try {
      const read = (await settings).language;
      if (isLanguage(read)) language = read;
    } catch {
      language = 'en'; // no settings yet (404) or no answer: English
    }
    await this.use(language);
  }

  /** Switches the interface to the language once its catalog is loaded. */
  async use(language: Language): Promise<void> {
    const catalog = await CATALOGS[language]();
    this.current.set({ language, catalog });
    this.document.documentElement.lang = language;
  }
}
