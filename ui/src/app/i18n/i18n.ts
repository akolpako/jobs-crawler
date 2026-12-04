import { computed, DOCUMENT, inject, Service, signal } from '@angular/core';
import { Catalog, en } from './en';
import { isLanguage, Language } from './language';

/** English is in the main bundle; Russian and German are chunks of their own, loaded only by who picks them. */
const CATALOGS: Readonly<Record<Language, () => Promise<Catalog>>> = {
  en: () => Promise.resolve(en),
  ru: () => import('./ru').then((m) => m.ru),
  de: () => import('./de').then((m) => m.de),
};

/** English as `en-GB`: day before month, 24 hours, the look the app always had. */
const LOCALES: Readonly<Record<Language, string>> = { en: 'en-GB', ru: 'ru', de: 'de' };

/** A day without time (`2026-11-16`) is that day where the user is, not midnight in UTC. */
function toDate(at: string | Date): Date {
  if (typeof at === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(at)) return new Date(`${at}T12:00`);
  return new Date(at);
}

/** The formats of dates, numbers and names of languages in one language of the interface. */
export class Formats {
  private readonly dateTimeFormat: Intl.DateTimeFormat;
  private readonly dayMonthFormat: Intl.DateTimeFormat;
  private readonly dayTimeFormat: Intl.DateTimeFormat;
  private readonly longDayFormat: Intl.DateTimeFormat;
  private readonly timeFormat: Intl.DateTimeFormat;
  private readonly dateFormat: Intl.DateTimeFormat;
  private readonly monthFormat: Intl.DateTimeFormat;
  private readonly numberFormat: Intl.NumberFormat;
  private readonly listFormat: Intl.ListFormat;
  private readonly languageNames: Intl.DisplayNames;

  constructor(readonly locale: string) {
    this.dateTimeFormat = new Intl.DateTimeFormat(locale, {
      dateStyle: 'medium',
      timeStyle: 'short',
    });
    this.dayMonthFormat = new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short' });
    this.dayTimeFormat = new Intl.DateTimeFormat(locale, {
      day: 'numeric',
      month: 'short',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    });
    this.longDayFormat = new Intl.DateTimeFormat(locale, {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
    });
    this.timeFormat = new Intl.DateTimeFormat(locale, {
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    });
    this.dateFormat = new Intl.DateTimeFormat(locale, {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });
    this.monthFormat = new Intl.DateTimeFormat(locale, { month: 'short', year: 'numeric' });
    this.numberFormat = new Intl.NumberFormat(locale);
    this.listFormat = new Intl.ListFormat(locale, { type: 'conjunction' });
    this.languageNames = new Intl.DisplayNames(locale, { type: 'language' });
  }

  /** `16 Nov 2026, 06:00`. */
  dateTime(at: string | Date): string {
    return this.dateTimeFormat.format(toDate(at));
  }

  /** `16 Nov`. */
  dayMonth(at: string | Date): string {
    return this.dayMonthFormat.format(toDate(at));
  }

  /** `16 Nov, 06:00`. */
  dayTime(at: string | Date): string {
    return this.dayTimeFormat.format(toDate(at));
  }

  /** `Monday 16 November`. */
  longDay(at: string | Date): string {
    return this.longDayFormat.format(toDate(at));
  }

  /** `06:00`. */
  time(at: string | Date): string {
    return this.timeFormat.format(toDate(at));
  }

  /** `16 Nov 2026`. */
  date(at: string | Date): string {
    return this.dateFormat.format(toDate(at));
  }

  /** `Nov 2026`. */
  month(at: string | Date): string {
    return this.monthFormat.format(toDate(at));
  }

  /** `a, b and c`. */
  list(items: readonly string[]): string {
    return this.listFormat.format(items);
  }

  number(n: number): string {
    return this.numberFormat.format(n);
  }

  /** The name of a language by its code, capitalised: `English`, `Английский`; the code itself when unknown. */
  languageName(code: string): string {
    let name: string | undefined;
    try {
      name = this.languageNames.of(code.trim().toLowerCase());
    } catch {
      name = undefined; // not a language code
    }
    if (!name) return code;
    return name.charAt(0).toLocaleUpperCase(this.locale) + name.slice(1);
  }
}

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
