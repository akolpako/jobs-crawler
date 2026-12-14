import {
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  linkedSignal,
  model,
  signal,
  untracked,
} from '@angular/core';
import { Formats, I18n } from '../../i18n/i18n';

/** Typing that pauses this long shows what is wrong with the text. */
const PAUSE_MS = 800;
let nextId = 0;

/** `10 Dec` in the year of `today`, `10 Dec 2025` before it. */
function written(f: Formats, iso: string, today: string): string {
  return iso.slice(0, 4) === today.slice(0, 4) ? f.dayMonth(iso) : f.date(iso);
}

/**
 * A day typed as the app writes it: it shows `10 Dec` and takes `today`, `yesterday`, `9 Dec` or `9.12.` in the
 * language of the interface. Its value is the ISO day, or `''` while the text names no day between `min` and `max`;
 * the field is then marked invalid and, once typing pauses or the field is left, says why under itself. Put it
 * inside the `<label>` that names it: the message is hidden from the label and describes the field instead.
 */
@Component({
  selector: 'app-day-field',
  template: `
    <input
      #field
      class="field day-field"
      type="text"
      autocomplete="off"
      [value]="text()"
      [placeholder]="placeholder()"
      [attr.aria-invalid]="invalid()"
      [attr.aria-describedby]="shown() ? problemId : null"
      (input)="typed(field.value)"
      (blur)="tidy()"
    />
    @if (shown()) {
      <span class="day-problem" aria-hidden="true" [id]="problemId">{{ problem() }}</span>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .day-field {
      width: 100%;
      max-width: 180px;
    }
    .day-field[aria-invalid='true'] {
      border-color: var(--red);
    }
    .day-problem {
      display: block;
      margin-top: 4px;
      color: var(--red);
      font-size: 12px;
      line-height: 1.4;
    }
  `,
})
export class DayField {
  private readonly i18n = inject(I18n);
  protected readonly problemId = `day-problem-${nextId++}`;
  /** The ISO day; `''` for none. */
  readonly value = model.required<string>();
  /** The ISO day of today in the zone of the pipeline. */
  readonly today = input.required<string>();
  /** The first day taken, ISO; none for no bound. */
  readonly min = input<string>();
  /** The last day taken, ISO; today when absent. */
  readonly max = input<string>();

  protected readonly text = linkedSignal<{ value: string; f: Formats }, string>({
    source: () => ({ value: this.value(), f: this.i18n.formats() }),
    computation: ({ value, f }, previous) => {
      if (previous && (value === '' || this.dayOf(previous.value) === value)) return previous.value;
      return value ? written(f, value, this.today()) : '';
    },
  });
  protected readonly placeholder = computed(() =>
    written(this.i18n.formats(), this.today(), this.today()),
  );
  protected readonly invalid = computed(
    () => this.text().trim() !== '' && this.dayOf(this.text()) === null,
  );

  /** Why the text names no day taken; `null` while it does or is empty. */
  protected readonly problem = computed(() => {
    const text = this.text().trim();
    if (text === '' || this.dayOf(text) !== null) return null;
    const f = this.i18n.formats();
    const words = this.i18n.t().shared.dayField;
    const today = this.today();
    if (f.parseDay(text, today) === null) return words.notDay(this.placeholder());
    const last = written(f, this.max() ?? today, today);
    const min = this.min();
    return min ? words.between(written(f, min, today), last) : words.upTo(last);
  });
  private readonly settled = signal(false);
  protected readonly shown = computed(() => this.settled() && this.problem() !== null);
  private pause: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.pause));
    effect(() => {
      const day = this.dayOf(untracked(this.text)) ?? '';
      if (untracked(this.value) !== day) this.value.set(day);
    });
  }

  protected typed(text: string): void {
    this.settled.set(false);
    clearTimeout(this.pause);
    this.pause = setTimeout(() => this.settled.set(true), PAUSE_MS);
    this.text.set(text);
    this.value.set(this.dayOf(text) ?? '');
  }

  /** A day once left is written as the app writes it. */
  protected tidy(): void {
    clearTimeout(this.pause);
    this.settled.set(true);
    const day = this.dayOf(this.text());
    if (day !== null) this.text.set(written(this.i18n.formats(), day, this.today()));
  }

  /** The day the text names when it lies between `min` and `max`; `null` otherwise. */
  private dayOf(text: string): string | null {
    const day = this.i18n.formats().parseDay(text, this.today());
    if (day === null) return null;
    const min = this.min();
    if (min && day < min) return null;
    return day > (this.max() ?? this.today()) ? null : day;
  }
}
