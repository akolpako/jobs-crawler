import {
  booleanAttribute,
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  output,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Application } from '../../api/application';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { Fact, FactGrid } from '../../shared/fact-grid/fact-grid';
import { FileRef, Files } from '../../shared/files/files';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { Pill } from '../../shared/pill/pill';
import { Timeline, TimelineEvent } from '../../shared/timeline/timeline';
import { Tip } from '../../shared/tip/tip';
import { appliedDay, FINAL_STATUSES, statusPill, when } from '../applied-view';
import { I18n } from '../../i18n/i18n';
import { DetailsForm } from './details-form';
import { EventDraft, EventForm } from './event-form';

/** What the pane shows in place of its actions or its information. */
type Mode = { kind: 'read' } | { kind: 'event'; preset: Partial<EventDraft> } | { kind: 'edit' };

const READ: Mode = { kind: 'read' };

/** The note that starts a follow-up, as the rules of follow-ups read it. */
const FOLLOW_UP = 'Follow-up sent';

/**
 * The selected application: what waits for the user by the rules of follow-ups as one row with its button, the
 * actions, the facts recorded, its events newest first and its files by name, a click copying the path; an empty
 * section is left out. A new event takes the place of the actions and
 * the details are edited in place of the information; nothing changes before the server answers, and the page reads
 * the application again after a stored change and after a 409 (`changed`), the form staying open after a 409.
 */
@Component({
  selector: 'app-applied-pane',
  imports: [
    RouterLink,
    CompanyAvatar,
    FactGrid,
    Timeline,
    Files,
    LoadProblem,
    Pill,
    Tip,
    EventForm,
    DetailsForm,
  ],
  host: { '[class.inline]': 'inline()' },
  template: `
    @let app = application();
    @let w = t().applied.pane;
    <div class="pane-head" [class.sr-only]="inline()">
      <app-company-avatar [name]="app.company" [size]="48" [logo]="logo()" />
      <div>
        <h3>{{ app.role }}</h3>
        <p>
          @if (app.companyId; as companyId) {
            <a routerLink="/companies" [queryParams]="{ id: companyId }" [appTip]="w.inCompanies">{{
              app.company
            }}</a>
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
      @if (reminder(); as row) {
        <app-load-problem
          class="reminder"
          kind="idle"
          [label]="w.quiet"
          [text]="row.text"
          [fix]="row.fix"
          quiet
          (retried)="row.act()"
        />
      }
      <div class="actions">
        <button
          type="button"
          class="btn primary"
          [appTip]="final() ? w.isFinal(statusName()) : null"
          (click)="addEvent()"
        >
          {{ final() ? w.addNote : w.addEvent }}
        </button>
        <button type="button" class="btn" (click)="edit()">
          {{ w.editDetails }}
        </button>
        @if (app.vacancyId) {
          <button type="button" class="btn" (click)="open.emit()">
            {{ w.openVacancy }} <kbd aria-hidden="true">o</kbd>
          </button>
        }
      </div>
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
          (saved)="stored(w.saved)"
          (stale)="changed.emit()"
          (cancelled)="close()"
        />
      </section>
    } @else {
      <section>
        <app-fact-grid [facts]="facts()" />
      </section>
    }
    @if (events().length > 0) {
      <section>
        <h4>{{ w.events }}</h4>
        <app-timeline layout="events" [events]="events()" />
      </section>
    }
    @if (files().length > 0) {
      <section>
        <h4>{{ w.files }}</h4>
        <app-files names [files]="files()" />
      </section>
    }

    <ng-template #statusFact>
      <app-pill [text]="statusPill().text" [tone]="statusPill().tone" />
    </ng-template>
    <ng-template #postingFact>
      @if (app.link; as link) {
        <a [href]="link" target="_blank" rel="noopener noreferrer" [appTip]="link"
          >{{ host(link) }} ↗</a
        >
      }
    </ng-template>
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
    .reminder {
      margin-top: 18px;
      border-block: 1px solid var(--line);
    }
    .reminder + .actions {
      margin-top: 12px;
    }
    :host(.inline) .pane-head + *,
    :host(.inline) .pane-head + .reminder {
      margin-top: 4px;
    }
    .done {
      margin: 18px 0 0;
    }
    section {
      margin-top: 24px;
    }
    h4 {
      margin: 0 0 12px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    section a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    @media (max-width: 899px) {
      .reminder ::ng-deep .problem {
        grid-template-columns: 18px minmax(0, 1fr);
        row-gap: 8px;
      }
      .reminder ::ng-deep .btn {
        grid-column: 2;
        justify-self: start;
      }
      app-files ::ng-deep .path {
        min-height: 40px;
      }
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
  /** Under its row on a phone: the row names the application and shows its status. */
  readonly inline = input(false, { transform: booleanAttribute });
  /** Asks to open the vacancy of the application. */
  readonly open = output();
  /** The application changed on the server, or a refusal says it did: the page reads it again. */
  readonly changed = output();
  /** Whether a form is open, so the page can name Esc among its keys. */
  readonly formShown = output<boolean>();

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

  private readonly statusFact = viewChild.required<TemplateRef<unknown>>('statusFact');
  private readonly postingFact = viewChild.required<TemplateRef<unknown>>('postingFact');

  protected readonly final = computed(() => FINAL_STATUSES.includes(this.application().status));
  protected readonly statusName = computed(
    () => this.t().applied.statuses[this.application().status],
  );
  protected readonly statusPill = computed(() =>
    statusPill(this.t().applied, this.application().status),
  );
  private readonly quiet = computed(() => this.application().quietDays ?? 0);

  /** What the rules of follow-ups suggest: a sentence and the button that does it; `null` for nothing. */
  protected readonly reminder = computed(() => {
    const w = this.t().applied.pane;
    switch (this.application().reminder) {
      case 'follow_up':
        return {
          text: w.quietFor(this.quiet()),
          fix: w.noteFollowUp,
          act: () => this.noteFollowUp(),
        };
      case 'no_answer':
        return {
          text: w.noAnswerAfter(this.quiet()),
          fix: w.markNoAnswer,
          act: () => this.noAnswer(),
        };
      default:
        return null;
    }
  });

  /** Only what is recorded; the status when it is not Applied, the default, and not on the row beside it. */
  protected readonly facts = computed((): Fact[] => {
    const app = this.application();
    const a = this.t().applied;
    const w = a.pane;
    const facts: Fact[] = [];
    if (app.status !== 'applied' && !this.inline())
      facts.push({ label: w.status, value: this.statusName(), template: this.statusFact() });
    facts.push({ label: w.applied, value: when(a, this.f(), app.appliedAt, this.today()) });
    if (app.channel) facts.push({ label: w.channel, value: app.channel });
    if (app.salary) facts.push({ label: w.salary, value: app.salary });
    if (app.link)
      facts.push({ label: w.posting, value: host(app.link), template: this.postingFact() });
    return facts;
  });

  /** What happened after the application; the day it went out is a fact above. */
  protected readonly events = computed((): TimelineEvent[] => {
    const app = this.application();
    const today = this.today();
    const a = this.t().applied;
    const f = this.f();
    return [...app.events].reverse().map((event): TimelineEvent =>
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
  });

  protected readonly files = computed((): FileRef[] => {
    const app = this.application();
    const kinds = this.t().applied.pane.fileKinds;
    return [
      ...(app.notePath ? [{ kind: kinds['note'], path: app.notePath }] : []),
      ...app.files.map((file) => ({ kind: kinds[file.kind] ?? file.kind, path: file.path })),
    ];
  });

  constructor() {
    effect(() => this.formShown.emit(this.mode().kind !== 'read'));
  }

  protected host(link: string): string {
    return host(link);
  }

  protected addEvent(): void {
    this.openForm({ kind: 'event', preset: {} });
  }

  protected noteFollowUp(): void {
    this.openForm({ kind: 'event', preset: { note: `${FOLLOW_UP} ` } });
  }

  protected noAnswer(): void {
    const note = this.t().applied.pane.noAnswerNote(this.quiet());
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
