import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, required, submit } from '@angular/forms/signals';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { Schedule } from '../api/settings';
import { problemMessage } from '../api/problem';
import { EVERY_HOURS, readRepeat, RepeatKind, repeatCron } from '../collect/schedule-repeat';
import { scheduleWords } from '../collect/schedule-words';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';
import { SaveBar } from '../shared/save-bar/save-bar';
import { SaveConflict } from '../shared/save-conflict/save-conflict';
import { focusWhenRendered } from '../shared/focus';
import { mineOr } from './rebase';
import { Settings } from '../api/settings';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Tip } from '../shared/tip/tip';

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
 * `mine`, typed against `was`, put on top of `now`. How often and when make one cron, so they are kept or taken
 * together.
 */
export function rebaseSchedule(was: Schedule, mine: ScheduleDraft, now: Schedule): ScheduleDraft {
  const before = toDraft(was);
  const stored = toDraft(now);
  const repeated = toSchedule(mine).cron !== toSchedule(before).cron;
  return {
    ...(repeated ? mine : stored),
    enabled: mineOr(before.enabled, mine.enabled, stored.enabled),
    zone: mineOr(before.zone, mine.zone, stored.zone),
  };
}

/**
 * When collections start on their own: on or off, a usual schedule or a Spring cron of its own, and the
 * time zone. A collection also starts after a day without a run, whatever the schedule says. A server started
 * without the schedule starts neither; the page says so and keeps what is set.
 */
@Component({
  selector: 'app-schedule-page',
  imports: [FormField, SaveBar, SaveConflict, LoadProblem, Tip],
  styleUrl: './switch.css',
  template: `
    @if (loadError(); as error) {
      <div class="screen-head">
        <div>
          <h2>{{ w().title }}</h2>
        </div>
      </div>
      @if (notConfigured()) {
        <app-load-problem kind="warn" quiet [text]="error" [fix]="''" />
      } @else {
        <app-load-problem [text]="error" (retried)="settings.reload()" />
      }
    } @else if (settings.hasValue()) {
      <form class="schedule" (submit)="save($event)" [attr.aria-label]="w().title">
        <div class="screen-head">
          <div>
            <h2 #heading tabindex="-1">{{ w().title }}</h2>
          </div>
        </div>
        @if (serverOff()) {
          <p class="server-off notice-warn">{{ w().serverOff }}</p>
        }
        <label class="switch on">
          <input type="checkbox" role="switch" [formField]="scheduleForm.enabled" />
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
            <b>{{ words().runs }}</b>{{ draft().enabled && !serverOff() ? '' : w().off }}.
          } @else if (!schedule().cron) {
            {{ w().giveTime }}
          } @else if (!serverOff() && draft().enabled && words().next) {
            <span [appTip]="w().runsTip(words().runs, schedule().cron)" tipReach
              >{{ w().nextRun }} <b>{{ words().next }}</b></span
            >
          }
        </p>
        <div aria-live="polite">
          @if (message(); as note) {
            <p
              #note
              tabindex="-1"
              class="message"
              [class]="'notice-' + note.kind"
              [textContent]="note.text"
            ></p>
          }
        </div>
      </form>
      <app-save-bar
        class="savebar"
        [changes]="{ changed: unsavedChanges(), added: 0, removed: 0 }"
        [busy]="scheduleForm().submitting()"
        [holdSave]="scheduleForm().invalid() || conflict() !== null"
        [refused]="conflict() !== null"
        (save)="save()"
        (discard)="discard()"
      >
        @if (conflict(); as text) {
          <app-save-conflict [text]="text" (reloaded)="reloadKeeping()" />
        }
      </app-save-bar>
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
      flex-wrap: wrap;
      max-width: 100%;
      gap: 2px;
      padding: 4px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel-2);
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
    .server-off {
      margin: 16px 0 0;
      overflow-wrap: anywhere;
    }
    .on {
      margin-top: 20px;
    }
    .savebar {
      margin: 24px -28px 0;
    }
    @media (max-width: 899px) {
      .savebar {
        margin: 24px -16px 0;
      }
      .seg button {
        min-height: 40px;
      }
      .fields .field-group {
        flex: 1 1 100%;
      }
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
  `,
})
export class SchedulePage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly injector = inject(Injector);
  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly note = viewChild<ElementRef<HTMLElement>>('note');
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.schedule);

  protected readonly settings = this.api.settings();
  protected readonly notConfigured = computed(() => {
    const error = this.settings.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    if (this.notConfigured()) {
      return this.t().settings.notConfigured;
    }
    return error ? problemMessage(error, this.t().problem) : null;
  });

  /** This server starts no collection on its own, whatever is saved here. */
  protected readonly serverOff = computed(
    () => this.settings.hasValue() && !this.settings.value().scheduleRuns,
  );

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

  /** The server's words of a save refused as stale; `null` once the stored version is read again. */
  protected readonly conflict = signal<string | null>(null);

  /** Back to the saved schedule; after a refused save that is read again. */
  protected discard(): void {
    if (!this.settings.hasValue()) return;
    this.draft.set(toDraft(this.settings.value().schedule));
    this.scheduleForm().reset();
    this.message.set(null);
    if (this.conflict() !== null) {
      this.conflict.set(null);
      this.settings.reload();
    }
    focusWhenRendered(this.injector, () => this.heading()?.nativeElement ?? null);
  }

  /** Reads the stored settings and puts the user's unsaved schedule back on top. */
  protected async reloadKeeping(): Promise<void> {
    if (!this.settings.hasValue()) return;
    let stored: Settings;
    try {
      stored = await this.api.readSettings();
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    const draft = rebaseSchedule(this.settings.value().schedule, this.draft(), stored.schedule);
    this.settings.value.set(stored);
    this.draft.set(draft);
    this.conflict.set(null);
    const words = this.t().settings;
    this.say('ok', this.unsavedChanges() > 0 ? words.rebased : words.alreadyStored);
  }

  private savedWords(enabled: boolean): string {
    if (!enabled) return this.w().savedOff;
    return this.serverOff() ? this.w().savedServerOff : this.w().savedOn;
  }

  private say(kind: 'ok' | 'error', text: string): void {
    this.message.set({ kind, text });
    focusWhenRendered(this.injector, () => this.note()?.nativeElement ?? null);
  }

  protected save(event?: Event): void {
    event?.preventDefault();
    if (!this.settings.hasValue()) return;
    const current = this.settings.value();
    submit(this.scheduleForm, async () => {
      this.message.set(null);
      this.conflict.set(null);
      const schedule = this.schedule();
      try {
        this.settings.value.set(await this.api.saveSettings({ ...current, schedule }));
        this.scheduleForm().reset();
        this.say('ok', this.savedWords(schedule.enabled));
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.conflict.set(problemMessage(error, this.t().problem));
          return;
        }
        this.say('error', problemMessage(error, this.t().problem));
      }
    });
  }
}
