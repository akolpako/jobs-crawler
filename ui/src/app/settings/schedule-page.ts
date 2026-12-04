import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { form, FormField, required, submit } from '@angular/forms/signals';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { Schedule } from '../api/settings';
import { problemMessage } from '../api/problem';
import { EVERY_HOURS, readRepeat, RepeatKind, repeatCron } from '../collect/schedule-repeat';
import { scheduleWords } from '../collect/schedule-words';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';

/** The form: a usual schedule as its choice and fields; `cron` is the one written by hand under Custom. */
interface ScheduleDraft {
  readonly enabled: boolean;
  readonly kind: RepeatKind;
  readonly at: string;
  /** Hours between runs as the select gives them, such as `6`. */
  readonly every: string;
  readonly cron: string;
  readonly zone: string;
}

const REPEATS: readonly RepeatKind[] = ['daily', 'weekdays', 'hours', 'custom'];

function toDraft(schedule: Schedule): ScheduleDraft {
  const repeat = readRepeat(schedule.cron);
  return {
    enabled: schedule.enabled,
    kind: repeat.kind,
    at: repeat.at,
    every: String(repeat.every),
    cron: repeat.cron,
    zone: schedule.zone,
  };
}

function toSchedule(draft: ScheduleDraft): Schedule {
  return {
    enabled: draft.enabled,
    cron: repeatCron({ ...draft, every: Number(draft.every) }),
    zone: draft.zone.trim(),
  };
}

const EMPTY = toDraft({ enabled: false, cron: '', zone: '' });

/** The fields of the form that differ from the saved schedule, as a save would send them. */
function scheduleChanges(draft: ScheduleDraft, saved: Schedule): number {
  const schedule = toSchedule(draft);
  return [
    schedule.enabled !== saved.enabled,
    schedule.cron !== repeatCron(readRepeat(saved.cron)),
    schedule.zone !== saved.zone,
  ].filter(Boolean).length;
}

/**
 * When collections start on their own: on or off, a usual schedule or a Spring cron of its own, and the
 * time zone. A collection also starts after a day without a run, whatever the schedule says.
 */
@Component({
  selector: 'app-schedule-page',
  imports: [FormField],
  template: `
    @if (loadError(); as error) {
      <p class="notice-error" role="alert">{{ error }}</p>
    } @else if (settings.hasValue()) {
      <form class="schedule" (submit)="save($event)" [attr.aria-label]="w().title">
        <div class="screen-head">
          <div>
            <h2>{{ w().title }}</h2>
            <p>{{ w().lead }}</p>
          </div>
        </div>
        <label class="check">
          <input type="checkbox" [formField]="scheduleForm.enabled" />
          {{ w().enabled }}
        </label>
        <div class="field-group repeat">
          <span class="field-label" id="repeat-label">{{ w().repeat }}</span>
          <div class="seg" role="group" aria-labelledby="repeat-label">
            @for (repeat of repeats; track repeat) {
              <button
                type="button"
                [attr.aria-pressed]="draft().kind === repeat"
                (click)="pick(repeat)"
              >
                {{ w().repeats[repeat] }}
              </button>
            }
          </div>
        </div>
        <div class="fields">
          @switch (draft().kind) {
            @case ('custom') {
              <label class="field-group">
                <span class="field-label">{{ w().cron }}</span>
                <input
                  class="field mono-in"
                  spellcheck="false"
                  [formField]="scheduleForm.cron"
                  aria-describedby="cron-hint"
                />
              </label>
            }
            @case ('hours') {
              <label class="field-group">
                <span class="field-label">{{ w().every }}</span>
                <select class="field" [formField]="scheduleForm.every">
                  @for (hours of everyHours; track hours) {
                    <option [value]="hours">
                      {{ w().hours(hours) }}
                    </option>
                  }
                </select>
              </label>
            }
            @default {
              <label class="field-group">
                <span class="field-label">{{ w().at }}</span>
                <input class="field" type="time" [formField]="scheduleForm.at" />
              </label>
            }
          }
          <label class="field-group">
            <span class="field-label">{{ w().zone }}</span>
            <input class="field" spellcheck="false" [formField]="scheduleForm.zone" />
          </label>
        </div>
        <p id="cron-hint" class="note">
          @if (draft().kind === 'custom') {
            {{ w().sixFields }} <code>0 0 6 * * *</code> {{ w().sixFieldsExample }}
            <b>{{ words().runs }}</b>{{ draft().enabled ? '' : w().off }}.
          } @else if (!schedule().cron) {
            {{ w().giveTime }}
          } @else {
            {{ w().collects }} <b>{{ words().runs }}</b>{{
              words().next ? w().next(words().next ?? '') : ''
            }}{{ draft().enabled ? '' : w().off }}. {{ w().cronIs }}
            <code>{{ schedule().cron }}</code>.
          }
        </p>
        <div aria-live="polite">
          @if (message(); as note) {
            <p class="message" [class]="'notice-' + note.kind">{{ note.text }}</p>
          }
        </div>
        <div class="actions">
          <button
            type="submit"
            class="btn primary"
            [disabled]="scheduleForm().invalid() || scheduleForm().submitting()"
          >
            {{ w().save }}
          </button>
        </div>
      </form>
    } @else {
      <p class="note" role="status">{{ t().common.loading }}</p>
    }
  `,
  styles: `
    .schedule {
      max-width: 640px;
    }
    .repeat {
      margin-top: 16px;
      justify-items: start;
    }
    .seg {
      display: inline-flex;
      max-width: 100%;
      gap: 2px;
      padding: 4px;
      overflow-x: auto;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel-2);
      scrollbar-width: none;
    }
    .seg button {
      padding: 4px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      font-size: var(--t-body);
      white-space: nowrap;
      cursor: pointer;
    }
    .seg button:hover {
      color: var(--text);
    }
    .seg button[aria-pressed='true'] {
      background: var(--panel);
      color: var(--text);
      font-weight: 500;
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .check {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-top: 20px;
      font-size: var(--t-body);
    }
    .check input {
      width: 16px;
      height: 16px;
      accent-color: var(--accent);
    }
    .fields {
      display: flex;
      flex-wrap: wrap;
      gap: 16px;
      margin-top: 16px;
    }
    .field-group {
      display: grid;
      gap: 4px;
    }
    .mono-in {
      font-family: var(--font-num);
    }
    .message {
      margin-top: 12px;
    }
    .actions {
      margin-top: 16px;
    }
  `,
})
export class SchedulePage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.schedule);

  protected readonly settings = this.api.settings();
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    if (error instanceof HttpErrorResponse && error.status === 404) {
      return this.t().settings.notConfigured;
    }
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected readonly repeats = REPEATS;
  protected readonly everyHours = EVERY_HOURS;
  protected readonly draft = linkedSignal<ScheduleDraft>(() =>
    this.settings.hasValue() ? toDraft(this.settings.value().schedule) : EMPTY,
  );
  protected readonly scheduleForm = form(this.draft, (path) => {
    required(path.cron, { when: ({ valueOf }) => valueOf(path.kind) === 'custom' });
    required(path.at, { when: ({ valueOf }) => valueOf(path.kind) !== 'hours' });
    required(path.zone);
  });
  /** The schedule as a save would send it. */
  protected readonly schedule = computed(() => toSchedule(this.draft()));
  readonly unsavedChanges = unsavedChanges(() =>
    this.settings.hasValue() ? scheduleChanges(this.draft(), this.settings.value().schedule) : 0,
  );
  protected readonly words = computed(() =>
    scheduleWords(this.i18n.t().collect.schedule, this.schedule(), new Date()),
  );

  /** A switch to Custom keeps the cron of the choice in the field to edit. */
  protected pick(kind: RepeatKind): void {
    this.draft.update((draft) => ({
      ...draft,
      cron: kind === 'custom' ? toSchedule(draft).cron : draft.cron,
      kind,
    }));
  }
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);

  protected save(event: Event): void {
    event.preventDefault();
    if (!this.settings.hasValue()) return;
    const current = this.settings.value();
    submit(this.scheduleForm, async () => {
      this.message.set(null);
      const schedule = this.schedule();
      try {
        this.settings.value.set(await this.api.saveSettings({ ...current, schedule }));
        this.scheduleForm().reset();
        this.message.set({
          kind: 'ok',
          text: schedule.enabled ? this.w().savedOn : this.w().savedOff,
        });
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.settings.reload();
          this.message.set({
            kind: 'error',
            text: this.t().settings.conflict,
          });
          return;
        }
        this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
      }
    });
  }
}
