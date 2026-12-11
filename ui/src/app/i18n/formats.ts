/** A day without time (`2026-11-16`) is that day where the user is, not midnight in UTC. */
function toDate(at: string | Date): Date {
  if (typeof at === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(at)) return new Date(`${at}T12:00`);
  return new Date(at);
}

function startOfDay(at: Date): number {
  return new Date(at.getFullYear(), at.getMonth(), at.getDate()).getTime();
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
    this.dateFormat = new Intl.DateTimeFormat(locale, {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });
    this.monthFormat = new Intl.DateTimeFormat(locale, { month: 'short', year: 'numeric' });
    this.numberFormat = new Intl.NumberFormat(locale);
    this.listFormat = new Intl.ListFormat(locale, { type: 'conjunction' });
    this.languageNames = new Intl.DisplayNames(locale, { type: 'language' });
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

  /** `1 204` in English, as the app always wrote thousands; `1 204` and `1.204` in Russian and German. */
  number(n: number): string {
    const text = this.numberFormat.format(n);
    return this.locale === 'en-GB' ? text.replace(/,/g, ' ') : text;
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
