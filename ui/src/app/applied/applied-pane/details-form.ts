import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, maxLength } from '@angular/forms/signals';
import { Application } from '../../api/application';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { DayField } from '../../shared/day-field/day-field';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { WriteControl } from '../../shared/writes';
import { I18n } from '../../i18n/i18n';

/** The longest channel or salary the server takes. */
const TEXT_LIMIT = 100;

interface DetailsDraft {
  /** ISO day. */
  readonly appliedAt: string;
  readonly channel: string;
  readonly salary: string;
}

/**
 * The day sent, the channel and the salary of the application, edited in place of its information. The day sent ends
 * at the day of the first event, or today without events; an emptied channel or salary is sent as `""`, which erases
 * it. Paths are not edited here: the skill writes them, and the server can neither erase a note path nor empty the
 * files.
 */
@Component({
  selector: 'app-details-form',
  imports: [FormField, DayField, StatusIcon, WriteControl],
  template: `
    <form
      class="pane-form"
      aria-labelledby="details-form-title"
      (submit)="save($event)"
      (keydown.escape)="cancel($event)"
    >
      <div class="form-head">
        <h4 id="details-form-title">{{ t().applied.details.title }}</h4>
        <app-status-icon kind="info" [label]="t().applied.details.hint" reach />
      </div>
      @if (error(); as message) {
        <p class="notice-error" role="alert">{{ message }}</p>
      }
      <label class="field-group">
        <span class="field-label">{{ t().applied.details.applied }}</span>
        <app-day-field
          [value]="draft().appliedAt"
          (valueChange)="setSent($event)"
          [today]="today()"
          [max]="latest()"
        />
      </label>
      <label class="field-group">
        <span class="field-label">{{ t().applied.details.channel }}</span>
        <input
          #channel
          class="field"
          [placeholder]="t().applied.details.channelPlaceholder"
          [formField]="detailsForm.channel"
        />
      </label>
      <label class="field-group">
        <span class="field-label">{{ t().applied.details.salary }}</span>
        <input
          class="field"
          [placeholder]="t().applied.details.salaryPlaceholder"
          [formField]="detailsForm.salary"
        />
      </label>
      <div class="foot">
        <button type="button" class="btn" (click)="cancelled.emit()">
          {{ t().applied.details.cancel }} <kbd aria-hidden="true">Esc</kbd>
        </button>
        <button
          type="submit"
          class="btn primary"
          [appWrite]="busy()"
          [disabled]="draft().appliedAt === ''"
        >
          {{ t().applied.details.save }}
        </button>
      </div>
    </form>
  `,
  styleUrl: './pane-form.css',
})
export class DetailsForm {
  private readonly api = inject(JobsApi);
  protected readonly t = inject(I18n).t;

  readonly application = input.required<Application>();
  /** The ISO day of today in the zone of the pipeline. */
  readonly today = input.required<string>();
  /** The change is stored. */
  readonly saved = output();
  /** The server refused with 409: the page reads the application again. */
  readonly stale = output();
  readonly cancelled = output();

  protected readonly draft = signal<DetailsDraft>({ appliedAt: '', channel: '', salary: '' });
  protected readonly detailsForm = form(this.draft, (path) => {
    maxLength(path.channel, TEXT_LIMIT);
    maxLength(path.salary, TEXT_LIMIT);
  });
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly latest = computed(() => this.application().events[0]?.at ?? this.today());
  private readonly channelField = viewChild.required<ElementRef<HTMLInputElement>>('channel');

  constructor() {
    afterNextRender(() => {
      const app = this.application();
      this.draft.set({
        appliedAt: app.appliedAt,
        channel: app.channel ?? '',
        salary: app.salary ?? '',
      });
      this.channelField().nativeElement.focus({ preventScroll: true });
    });
  }

  protected async save(event: Event): Promise<void> {
    event.preventDefault();
    if (this.busy() || this.draft().appliedAt === '') return;
    const app = this.application();
    const { appliedAt, channel, salary } = this.draft();
    this.busy.set(true);
    try {
      await this.api.changeApplication(app.id, {
        version: app.version,
        appliedAt,
        channel: channel.trim(),
        salary: salary.trim(),
      });
      this.saved.emit();
    } catch (error) {
      this.refused(error);
    } finally {
      this.busy.set(false);
    }
  }

  protected setSent(appliedAt: string): void {
    this.draft.update((draft) => ({ ...draft, appliedAt }));
  }

  protected cancel(event: Event): void {
    event.preventDefault();
    this.cancelled.emit();
  }

  private refused(error: unknown): void {
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.error.set(`${problemMessage(error, this.t().problem)} ${this.t().applied.details.kept}`);
      this.stale.emit();
      return;
    }
    this.error.set(problemMessage(error, this.t().problem));
  }
}
