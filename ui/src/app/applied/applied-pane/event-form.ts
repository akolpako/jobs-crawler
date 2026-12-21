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
import { Application, ApplicationStatus } from '../../api/application';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { Confirm } from '../../shared/confirm/confirm';
import { WriteControl } from '../../shared/writes';
import { Question } from '../../shared/confirm/question';
import { DayField } from '../../shared/day-field/day-field';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { appliedDay, FINAL_STATUSES } from '../applied-view';
import { I18n } from '../../i18n/i18n';

/** What the form of a new event holds; an empty status is a note. */
export interface EventDraft {
  readonly status: ApplicationStatus | '';
  /** ISO day. */
  readonly at: string;
  readonly note: string;
}

/** The longest note the server takes. */
export const NOTE_LIMIT = 500;

/**
 * The form of a new event of the application: a status of `nextStatuses` or a note only, its day and a note. The day
 * of a status change starts at the day of the last change, which the server requires, otherwise at the day sent; it
 * ends today. A final status (`rejected`, `withdrawn`) asks first. A refusal keeps what was typed; a 409 also asks
 * the page to read the application again (`stale`), whose statuses the form then offers.
 */
@Component({
  selector: 'app-event-form',
  imports: [FormField, Confirm, DayField, StatusIcon, WriteControl],
  template: `
    <form
      class="pane-form"
      aria-labelledby="event-form-title"
      (submit)="send($event)"
      (keydown.escape)="cancel($event)"
    >
      <div class="form-head">
        <h4 id="event-form-title">{{ name() }}</h4>
        <app-status-icon kind="info" [label]="hint()" reach />
      </div>
      @if (error(); as message) {
        <p class="notice-error" role="alert">{{ message }}</p>
      }
      <div class="row2">
        <label class="field-group">
          <span class="field-label">{{ t().applied.event.status }}</span>
          <select class="field" [formField]="eventForm.status">
            <option value="">{{ t().applied.event.noteOnly }}</option>
            @for (option of options(); track option.status) {
              <option [value]="option.status">{{ option.label }}</option>
            }
          </select>
        </label>
        <label class="field-group">
          <span class="field-label">{{ t().applied.event.day }}</span>
          <app-day-field
            [value]="draft().at"
            (valueChange)="setDay($event)"
            [today]="today()"
            [min]="from()"
          />
        </label>
      </div>
      <label class="field-group">
        <span class="field-label"
          >{{ t().applied.event.note }}
          @if (draft().note.length >= countFrom) {
            <span class="count" aria-hidden="true">{{ draft().note.length }} / {{ limit }}</span>
          }
        </span>
        <textarea
          #note
          class="field"
          [placeholder]="t().applied.event.notePlaceholder"
          [formField]="eventForm.note"
        ></textarea>
      </label>
      <div class="foot">
        <button type="button" class="btn" (click)="cancelled.emit()">
          {{ t().applied.event.cancel }} <kbd aria-hidden="true">Esc</kbd>
        </button>
        <button type="submit" class="btn primary" [appWrite]="busy()" [disabled]="!ready()">
          {{ name() }}
        </button>
      </div>
    </form>
    @if (question(); as asked) {
      <app-confirm [question]="asked" (answered)="answer($event)" />
    }
  `,
  styleUrl: './pane-form.css',
})
export class EventForm {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  readonly application = input.required<Application>();
  /** The ISO day of today in the zone of the pipeline. */
  readonly today = input.required<string>();
  /** What the form starts with, such as the note of a follow-up; `null` for a note of today. */
  readonly preset = input<Partial<EventDraft> | null>(null);
  /** The event is stored: what the pane says about it. */
  readonly added = output<string>();
  /** The server refused with 409: the page reads the application again. */
  readonly stale = output();
  readonly cancelled = output();

  protected readonly limit = NOTE_LIMIT;
  /** The counter shows near the limit only. */
  protected readonly countFrom = NOTE_LIMIT - 100;
  protected readonly draft = signal<EventDraft>({ status: '', at: '', note: '' });
  protected readonly eventForm = form(this.draft, (path) => {
    maxLength(path.note, NOTE_LIMIT);
  });
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly question = signal<Question | null>(null);
  private readonly noteField = viewChild.required<ElementRef<HTMLTextAreaElement>>('note');

  protected readonly options = computed(() => {
    const app = this.application();
    const w = this.t().applied;
    return app.nextStatuses.map((status) => ({
      status,
      label: status === app.status ? w.event.again(w.statuses[status]) : w.statuses[status],
    }));
  });
  /** The status chosen, if the application still offers it. */
  private readonly status = computed(() => {
    const status = this.draft().status;
    return this.application().nextStatuses.find((next) => next === status) ?? null;
  });
  protected readonly from = computed(() => {
    const app = this.application();
    if (this.status() === null) return app.appliedAt;
    return app.events.filter((event) => event.status !== null).at(-1)?.at ?? app.appliedAt;
  });
  /** A day is typed and a status is chosen or a note written. */
  protected readonly ready = computed(
    () =>
      this.draft().at >= this.from() && (this.status() !== null || this.draft().note.trim() !== ''),
  );
  private readonly final = computed(() => FINAL_STATUSES.includes(this.application().status));
  /** One name for the button that opened the form, its heading and its submit. */
  protected readonly name = computed(() =>
    this.final() ? this.t().applied.pane.addNote : this.t().applied.pane.addEvent,
  );
  protected readonly hint = computed(() =>
    this.final() ? this.t().applied.event.noteKeepsStatus : this.t().applied.event.cannotRemove,
  );

  constructor() {
    afterNextRender(() => {
      this.draft.set({ status: '', at: this.today(), note: '', ...this.preset() });
      this.noteField().nativeElement.focus({ preventScroll: true });
    });
  }

  protected setDay(at: string): void {
    this.draft.update((draft) => ({ ...draft, at }));
  }

  protected send(event: Event): void {
    event.preventDefault();
    if (!this.ready() || this.busy()) return;
    this.ask();
  }

  protected answer(go: boolean): void {
    this.question.set(null);
    if (go) void this.store();
  }

  protected cancel(event: Event): void {
    if (this.question()) return;
    event.preventDefault();
    this.cancelled.emit();
  }

  /** A final status asks first; the rest go straight to the server. */
  private ask(): void {
    const status = this.status();
    const app = this.application();
    if (
      status === null ||
      !FINAL_STATUSES.includes(status) ||
      FINAL_STATUSES.includes(app.status)
    ) {
      void this.store();
      return;
    }
    const w = this.t().applied;
    const word = w.statuses[status].toLocaleLowerCase(this.i18n.formats().locale);
    this.question.set({
      title: w.event.markAs(word),
      text: w.event.becomes(app.role, app.company, word),
      confirm: w.event.mark(word),
    });
  }

  private async store(): Promise<void> {
    const app = this.application();
    const status = this.status();
    const { at, note } = this.draft();
    this.busy.set(true);
    try {
      await this.api.changeApplication(app.id, {
        version: app.version,
        event: { at, status, note: note.trim() || null },
      });
      const w = this.t().applied;
      const day = appliedDay(this.i18n.formats(), at, this.today());
      this.added.emit(status ? w.event.added(w.statuses[status], day) : w.event.noteAdded(day));
    } catch (error) {
      this.refused(error);
    } finally {
      this.busy.set(false);
    }
  }

  private refused(error: unknown): void {
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.error.set(`${problemMessage(error, this.t().problem)} ${this.t().applied.event.kept}`);
      this.stale.emit();
      return;
    }
    this.error.set(problemMessage(error, this.t().problem));
  }
}
