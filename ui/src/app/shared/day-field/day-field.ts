import {
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  model,
  untracked,
} from '@angular/core';
import { Formats, I18n } from '../../i18n/i18n';

/** `10 Dec` in the year of `today`, `10 Dec 2025` before it. */
function written(f: Formats, iso: string, today: string): string {
  return iso.slice(0, 4) === today.slice(0, 4) ? f.dayMonth(iso) : f.date(iso);
}

/**
 * A day typed as the app writes it: it shows `10 Dec` and takes `today`, `yesterday`, `9 Dec` or `9.12.` in the
 * language of the interface. Its value is the ISO day, or `''` while the text names no day between `min` and `max`;
 * the field is then marked invalid. Put it inside the `<label>` that names it.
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
      (input)="typed(field.value)"
      (blur)="tidy()"
    />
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
  `,
})
export class DayField {
  private readonly i18n = inject(I18n);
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

  constructor() {
    effect(() => {
      const day = this.dayOf(untracked(this.text)) ?? '';
      if (untracked(this.value) !== day) this.value.set(day);
    });
  }

  protected typed(text: string): void {
    this.text.set(text);
    this.value.set(this.dayOf(text) ?? '');
  }

  /** A day once left is written as the app writes it. */
  protected tidy(): void {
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
