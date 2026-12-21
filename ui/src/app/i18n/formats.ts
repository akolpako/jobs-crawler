/** A day without time (`2026-11-16`) is that day where the user is, not midnight in UTC. */
function toDate(at: string | Date): Date {
  if (typeof at === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(at)) return new Date(`${at}T12:00`);
  return new Date(at);
}

function startOfDay(at: Date): number {
  return new Date(at.getFullYear(), at.getMonth(), at.getDate()).getTime();
}

/** The day `days` after the ISO day `iso`. */
function shiftDay(iso: string, days: number): string {
  const date = new Date(`${iso}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/** The ISO day itself when the calendar has it (no 31 Feb); `null` otherwise. */
function validDay(iso: string): string | null {
  const date = new Date(`${iso}T12:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === iso ? iso : null;
}

/** The names of a month in a locale, lower case without dots: alone and in a date, short and long. */
function monthNames(locale: string, month: number): string[] {
  const date = new Date(Date.UTC(2026, month - 1, 15, 12));
  const names = new Set<string>();
  for (const style of ['short', 'long'] as const) {
    names.add(new Intl.DateTimeFormat(locale, { month: style, timeZone: 'UTC' }).format(date));
    const inDate = new Intl.DateTimeFormat(locale, {
      day: 'numeric',
      month: style,
      timeZone: 'UTC',
    })
      .formatToParts(date)
      .find((part) => part.type === 'month')?.value;
    if (inDate) names.add(inDate);
  }
  return [...names].map((name) => name.toLocaleLowerCase(locale).replace(/\./g, ''));
}

/** The formats of dates, numbers and names of languages in one language of the interface. */
export class Formats {
  private readonly dateTimeFormat: Intl.DateTimeFormat;
  private readonly dayMonthFormat: Intl.DateTimeFormat;
  private readonly dayTimeFormat: Intl.DateTimeFormat;
  private readonly longDayFormat: Intl.DateTimeFormat;
  private readonly timeFormat: Intl.DateTimeFormat;
  private readonly clockFormat: Intl.DateTimeFormat;
  private readonly dateFormat: Intl.DateTimeFormat;
  private readonly monthFormat: Intl.DateTimeFormat;
  private readonly numberFormat: Intl.NumberFormat;
  private readonly listFormat: Intl.ListFormat;
  private readonly languageNames: Intl.DisplayNames;
  private readonly countryNames: Intl.DisplayNames;
  private readonly relativeDay: Intl.RelativeTimeFormat;
  private readonly tenthsFormat: Intl.NumberFormat;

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
    this.clockFormat = new Intl.DateTimeFormat(locale, {
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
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
    this.countryNames = new Intl.DisplayNames(locale, { type: 'region' });
    this.relativeDay = new Intl.RelativeTimeFormat(locale, { numeric: 'auto' });
    this.tenthsFormat = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 });
  }

  /**
   * The one way the app names a past moment: `today 06:00` and `yesterday 15:58` near `now`, `11 Nov` earlier in the
   * year, `11 Nov 2025` before it.
   */
  moment(at: string | Date, now: Date): string {
    const date = toDate(at);
    const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
    if (days === 0 || days === 1)
      return `${this.relativeDay.format(-days, 'day')} ${this.time(date)}`;
    return date.getFullYear() === now.getFullYear() ? this.dayMonth(date) : this.date(date);
  }

  /** A count short from a thousand on: `452`, then `15.6` passed to `thousands`, which adds its word (`15.6k`). */
  short(n: number, thousands: (n: string) => string): string {
    return n < 1000
      ? this.number(n)
      : thousands(this.tenthsFormat.format(Math.round(n / 100) / 10));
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

  /** `06:00:20`. */
  clock(at: string | Date): string {
    return this.clockFormat.format(toDate(at));
  }

  /** `16 Nov 2026`. */
  date(at: string | Date): string {
    return this.dateFormat.format(toDate(at));
  }

  /** `Nov 2026`. */
  month(at: string | Date): string {
    return this.monthFormat.format(toDate(at));
  }

  /**
   * The ISO day a person typed, as the app writes it or shorter: `today`, `yesterday` in the language, `10 Dec`,
   * `10. Dez.`, `10 дек. 2025 г.`, `10.12.`, `2026-12-10`. A day without a year is the last such day up to `today`.
   * `null` for text that names no day.
   */
  parseDay(text: string, today: string): string | null {
    const typed = text.trim().toLocaleLowerCase(this.locale).replace(/\s+/g, ' ');
    if (!typed) return null;
    if (typed === this.relativeWord(0)) return today;
    if (typed === this.relativeWord(-1)) return shiftDay(today, -1);
    if (/^\d{4}-\d{2}-\d{2}$/.test(typed)) return validDay(typed);
    const numeric = /^(\d{1,2})[./](\d{1,2})[./]?(\d{4})?$/.exec(typed);
    if (numeric) return this.dayIn(Number(numeric[1]), Number(numeric[2]), numeric[3], today);
    const named = /^(\d{1,2})\.? ?(\p{L}+)\.?,? ?(?:(\d{4})(?: ?г\.?)?)?$/u.exec(typed);
    if (!named) return null;
    const month = this.monthOf(named[2]);
    return month === null ? null : this.dayIn(Number(named[1]), month, named[3], today);
  }

  private relativeWord(days: number): string {
    return this.relativeDay.format(days, 'day').toLocaleLowerCase(this.locale);
  }

  /** The month 1–12 whose name starts with the first three letters typed, in its short or long form. */
  private monthOf(word: string): number | null {
    if (word.length < 3) return null;
    const start = word.slice(0, 3);
    for (let month = 1; month <= 12; month++) {
      const names = monthNames(this.locale, month);
      if (names.some((name) => name.startsWith(start))) return month;
    }
    return null;
  }

  private dayIn(
    day: number,
    month: number,
    year: string | undefined,
    today: string,
  ): string | null {
    const pad = (n: number) => String(n).padStart(2, '0');
    const thisYear = Number(today.slice(0, 4));
    const iso = (y: number) => validDay(`${y}-${pad(month)}-${pad(day)}`);
    if (year) return iso(Number(year));
    const found = iso(thisYear);
    return found !== null && found > today ? iso(thisYear - 1) : found;
  }

  /** `a, b and c`. */
  list(items: readonly string[]): string {
    return this.listFormat.format(items);
  }

  /** `1 204` in English, as the app always wrote thousands; `1 204` and `1.204` in Russian and German. */
  number(n: number): string {
    const text = this.numberFormat.format(n);
    return this.locale === 'en-GB' ? text.replace(/,/g, ' ') : text;
  }

  /** The name of a country by its ISO 3166 code: `Spanien`; `fallback` when the code is not one the locale knows. */
  countryName(code: string, fallback: string): string {
    let name: string | undefined;
    try {
      name = this.countryNames.of(code.trim().toUpperCase());
    } catch {
      name = undefined; // not a country code
    }
    return name && name !== code.trim().toUpperCase() ? name : fallback;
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
