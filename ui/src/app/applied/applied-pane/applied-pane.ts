import { Component, computed, inject, input, linkedSignal, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Application } from '../../api/application';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { FileRef, Files } from '../../shared/files/files';
import { KvPair, Kv } from '../../shared/kv/kv';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { Timeline, TimelineEvent } from '../../shared/timeline/timeline';
import { ago, appliedDay, FINAL_STATUSES, statusPill } from '../applied-view';
import { I18n } from '../../i18n/i18n';
import { DetailsForm } from './details-form';
import { EventDraft, EventForm } from './event-form';

/** What the pane shows in place of its actions or its information. */
type Mode = { kind: 'read' } | { kind: 'event'; preset: Partial<EventDraft> } | { kind: 'edit' };

const READ: Mode = { kind: 'read' };

/** The note that starts a follow-up, as the rules of follow-ups read it. */
const FOLLOW_UP = 'Follow-up sent';

/**
 * The selected application: what waits for the user by the rules of follow-ups, its actions, its information, its
 * events newest first and its files, a click on a path copying it. A new event takes the place of the actions and
 * the details are edited in place of the information; nothing changes before the server answers, and the page reads
 * the application again after a stored change and after a 409 (`changed`), the form staying open after a 409.
 */
@Component({
  selector: 'app-applied-pane',
  imports: [RouterLink, CompanyAvatar, Kv, Timeline, Files, StatusIcon, EventForm, DetailsForm],
  template: `
    @let app = application();
    @let w = t().applied.pane;
    <div class="pane-head">
      <app-company-avatar [name]="app.company" [size]="48" [logo]="logo()" />
      <div>
        <h3>{{ app.role }}</h3>
        <p>
          @if (app.companyId; as companyId) {
            <a
              routerLink="/companies"
              [queryParams]="{ id: companyId }"
              [title]="t().applied.pane.inCompanies(app.company)"
              >{{ app.company }}</a
            >
          } @else {
            {{ app.company }}
          }
        </p>
      </div>
    </div>

    @if (done(); as text) {
      <p class="notice-ok done" role="status">{{ text }}</p>
    }
    @if (mode().kind === 'read') {
      @if (app.reminder === 'follow_up') {
        <div class="state-note" role="note">
          <app-status-icon kind="idle" [label]="t().applied.pane.quiet" />
          <div>
            <b>{{ t().applied.pane.noAnswerFor(quiet()) }}</b>
            {{ t().applied.pane.timeForFollowUp }}<br />
            <button type="button" class="btn" (click)="noteFollowUp()">{{ w.noteFollowUp }}</button>
          </div>
        </div>
      } @else if (app.reminder === 'no_answer') {
        <div class="state-note" role="note">
          <app-status-icon kind="idle" [label]="t().applied.pane.quiet" />
          <div>
            <b>{{ t().applied.pane.noAnswerAfter(quiet()) }}</b> {{ t().applied.pane.mayClose
            }}<br />
            <button type="button" class="btn" (click)="noResponse()">{{ w.markNoResponse }}</button>
          </div>
        </div>
      }
      <div class="actions">
        <button type="button" class="btn primary" (click)="addEvent()">
          {{ final() ? t().applied.pane.addNote : t().applied.pane.addEvent }}
        </button>
        <button type="button" class="btn" (click)="edit()">
          {{ t().applied.pane.editDetails }}
        </button>
        @if (app.vacancyId) {
          <button type="button" class="btn" (click)="open.emit()">
            {{ t().applied.pane.openVacancy }} <kbd>o</kbd>
          </button>
        }
      </div>
      @if (final()) {
        <p class="state-note" role="note">
          <app-status-icon kind="idle" [label]="t().applied.pane.final" />
          <span
            ><b>{{ t().applied.pane.isFinal(statusName()) }}</b>
            {{ t().applied.pane.onlyNotes }}</span
          >
        </p>
      }
    }
    @if (mode(); as shown) {
      @if (shown.kind === 'event') {
        <app-event-form
          [application]="app"
          [today]="today()"
          [preset]="shown.preset"
          (added)="stored($event)"
          (stale)="changed.emit()"
          (cancelled)="close()"
        />
      }
    }

    @if (mode().kind === 'edit') {
      <section>
        <app-details-form
          [application]="app"
          [today]="today()"
          (saved)="stored(t().applied.pane.saved)"
          (stale)="changed.emit()"
          (cancelled)="close()"
        />
      </section>
    } @else {
      <section>
        <h4>{{ t().applied.pane.information }}</h4>
        <app-kv [pairs]="information()" />
      </section>
    }
    <section>
      <h4>
        {{ t().applied.pane.events }} {{ ' ' }}<small>{{ t().applied.pane.newestFirst }}</small>
      </h4>
      <app-timeline layout="events" [events]="events()" />
    </section>
    <section>
      <h4>
        {{ t().applied.pane.files }}
        @if (files().length > 0) {
          <small>{{ t().applied.pane.clickToCopy }}</small>
        }
      </h4>
      @if (files().length > 0) {
        <app-files [files]="files()" />
      } @else {
        <p class="no-files">
          {{ t().applied.pane.noFiles }} <code class="mono">/jobs status</code>
          {{ w.noFilesAfter }}
        </p>
      }
    </section>
  `,
  styles: `
    :host {
      display: block;
    }
    .pane-head {
      display: flex;
      gap: 14px;
      align-items: center;
    }
    h3 {
      margin: 0;
      font-size: var(--t-title);
      overflow-wrap: anywhere;
    }
    .pane-head p {
      margin: 2px 0 0;
      color: var(--muted);
    }
    .pane-head a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    .pane-head a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-top: 18px;
    }
    .state-note {
      display: flex;
      gap: 10px;
      align-items: flex-start;
      margin: 18px 0 0;
      padding: 10px 12px;
      border-radius: var(--r-m);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-body);
    }
    .state-note b {
      color: var(--text);
      font-weight: 500;
    }
    .state-note .btn {
      margin-top: 8px;
    }
    .done {
      margin: 18px 0 0;
    }
    section {
      margin-top: 28px;
    }
    h4 {
      margin: 0 0 12px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h4 small {
      margin-left: 8px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
    .no-files {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .no-files .mono {
      white-space: nowrap;
    }
  `,
})
export class AppliedPane {
  protected readonly t = inject(I18n).t;
  private readonly f = inject(I18n).formats;
  readonly application = input.required<Application>();
  /** The ISO day of today in the zone of the pipeline. */
  readonly today = input.required<string>();
  /** The company's logo; `null` for the initials. */
  readonly logo = input<string | null>(null);
  /** Asks to open the vacancy of the application. */
  readonly open = output();
  /** The application changed on the server, or a refusal says it did: the page reads it again. */
  readonly changed = output();

  /** The id alone, so a fresh copy of the same application read again keeps the form and the message. */
  private readonly shownId = computed(() => this.application().id);
  /** A form opened for one application closes when another is shown. */
  protected readonly mode = linkedSignal<string, Mode>({
    source: this.shownId,
    computation: () => READ,
  });
  /** What the last stored change says, until the next action or another application. */
  protected readonly done = linkedSignal<string, string | null>({
    source: this.shownId,
    computation: () => null,
  });

  protected readonly final = computed(() => FINAL_STATUSES.includes(this.application().status));
  protected readonly statusName = computed(
    () => this.t().applied.statuses[this.application().status],
  );
  protected readonly quiet = computed(() => {
    return this.t().applied.pane.days(this.application().quietDays ?? 0);
  });

  protected readonly information = computed((): KvPair[] => {
    const app = this.application();
    const today = this.today();
    const since = app.events.filter((event) => event.status !== null).at(-1);
    const a = this.t().applied;
    const w = a.pane;
    const f = this.f();
    return [
      {
        label: w.status,
        value: since ? w.since(appliedDay(f, since.at, today)) : '',
        pill: statusPill(a, app.status),
      },
      {
        label: w.sent,
        value: `${appliedDay(f, app.appliedAt, today)} · ${ago(a, app.appliedAt, today)}`,
      },
      { label: w.channel, value: app.channel ?? w.notRecorded, faint: app.channel === null },
      { label: w.salary, value: app.salary ?? w.notRecorded, faint: app.salary === null },
      app.link
        ? { label: w.posting, value: host(app.link), href: app.link }
        : { label: w.posting, value: w.noLink, faint: true },
      { label: w.recorded, value: app.vacancyId ? w.fromPrepare : w.byYou },
    ];
  });

  protected readonly events = computed((): TimelineEvent[] => {
    const app = this.application();
    const today = this.today();
    const a = this.t().applied;
    const f = this.f();
    const changes = [...app.events].reverse().map((event): TimelineEvent =>
      event.status
        ? {
            date: event.at,
            when: appliedDay(f, event.at, today),
            kind: 'status',
            status: a.statuses[event.status],
            tone: statusPill(a, event.status).tone,
            text: event.note ?? '',
          }
        : {
            date: event.at,
            when: appliedDay(f, event.at, today),
            kind: 'note',
            text: event.note ?? '',
          },
    );
    return [
      ...changes,
      {
        date: app.appliedAt,
        when: appliedDay(f, app.appliedAt, today),
        kind: 'sent',
        text: app.channel ? a.pane.sentThrough(app.channel) : a.pane.sentPlain,
      },
    ];
  });

  protected readonly files = computed((): FileRef[] => {
    const app = this.application();
    const kinds = this.t().applied.pane.fileKinds;
    return [
      ...(app.notePath ? [{ kind: kinds['note'], path: app.notePath }] : []),
      ...app.files.map((file) => ({ kind: kinds[file.kind] ?? file.kind, path: file.path })),
    ];
  });

  protected addEvent(): void {
    this.openForm({ kind: 'event', preset: {} });
  }

  protected noteFollowUp(): void {
    this.openForm({ kind: 'event', preset: { note: `${FOLLOW_UP} ` } });
  }

  protected noResponse(): void {
    const note = this.t().applied.pane.noResponseNote(this.quiet());
    this.openForm({ kind: 'event', preset: { status: 'no_response', note } });
  }

  protected edit(): void {
    this.openForm({ kind: 'edit' });
  }

  protected close(): void {
    this.mode.set(READ);
  }

  protected stored(text: string): void {
    this.mode.set(READ);
    this.done.set(text);
    this.changed.emit();
  }

  private openForm(mode: Mode): void {
    this.done.set(null);
    this.mode.set(mode);
  }
}

/** `https://www.jobs.ch/en/…` reads `jobs.ch`; a link that is no address reads as it is. */
function host(link: string): string {
  try {
    return new URL(link).host.replace(/^www\./, '');
  } catch {
    return link;
  }
}
