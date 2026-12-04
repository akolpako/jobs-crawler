import { HttpErrorResponse } from '@angular/common/http';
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

/** The browser remembers the last language the server gave, for a reload while the server is down. */
const REMEMBERED = 'jobs.language';

/**
 * The language of the interface: its catalog and formats as signals, so a change redraws the app without a reload.
 * The app starts in the language of the settings: English without them, the language last read when the server
 * does not answer.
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

  /**
   * Switches to the language of the settings as read. Without settings (404) English; when the server does not
   * answer, the language this browser last read, English if none.
   */
  async follow(settings: Promise<{ readonly language?: unknown }>): Promise<void> {
    await this.use(await this.read(settings));
  }

  private async read(settings: Promise<{ readonly language?: unknown }>): Promise<Language> {
    try {
      const read = (await settings).language;
      return isLanguage(read) ? read : 'en';
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 404) return 'en';
      const remembered = globalThis.localStorage?.getItem(REMEMBERED);
      return isLanguage(remembered) ? remembered : 'en';
    }
  }

  /** Switches the interface to the language once its catalog is loaded. */
  async use(language: Language): Promise<void> {
    const catalog = await CATALOGS[language]();
    this.current.set({ language, catalog });
    this.document.documentElement.lang = language;
    globalThis.localStorage?.setItem(REMEMBERED, language);
  }
}
