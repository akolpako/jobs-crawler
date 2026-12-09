import {
  Component,
  computed,
  inject,
  input,
  model,
  output,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { RejectReason } from '../../api/review';
import { Company, logoAddress } from '../../api/company';
import { CriteriaVersion } from '../../api/criteria';
import { VacancyDetail } from '../../api/vacancy';
import { bandRule } from '../../evaluate/rated-view';
import { vacancyFacts } from '../../review/review-view';
import { reviewsText } from '../../review/vacancy-preview/vacancy-preview';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { CompanyCard } from '../../shared/company-card/company-card';
import { FactGrid } from '../../shared/fact-grid/fact-grid';
import { PlaceName } from '../../shared/place/place';
import { RatingWhy } from '../../shared/rating-why/rating-why';
import { ReasonPicker } from '../../shared/reason-picker/reason-picker';
import { RedFlag } from '../../shared/red-flag/red-flag';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { MinusMark, minusMarks, VacancyText } from '../../shared/vacancy-text/vacancy-text';
import { ratingBreakdown, ratingChips, recentRedFlags } from '../../vacancy/vacancy-view';
import { CvFitPart } from '../cv/cv-fit';
import { PrepareListId } from '../prepare-lists';
import { closedFrom, dayOf, outcomeText, PrepareOutcome } from '../prepare-view';
import { I18n } from '../../i18n/i18n';

/**
 * The selected vacancy of a Prepare list: the head with the menu of similar postings (`[similar]`), the actions, what
 * comes next, then two tabs: the CV for this vacancy with its recommendations, and what the Review pane shows (facts,
 * why it is in its band, company and text). Closed, where nothing is sent, shows the vacancy without tabs. The rows of Prepare come from `GET /api/vacancies`, not from the review, so the pane reads the vacancy, its
 * company and the criteria version it was rated by, as the Vacancy screen does. A vacancy decided in this visit shows
 * what was done instead of the actions.
 */
/** The tabs of the pane: the CV for this vacancy with its recommendations, or the vacancy itself. */
export type PrepareTab = 'cv' | 'vacancy';

@Component({
  selector: 'app-prepare-pane',
  imports: [
    NgTemplateOutlet,
    RouterLink,
    CompanyAvatar,
    CompanyCard,
    CvFitPart,
    FactGrid,
    PlaceName,
    RatingWhy,
    ReasonPicker,
    RedFlag,
    StatusIcon,
    VacancyText,
  ],
  template: `
    <div class="pane-head">
      <app-company-avatar [name]="vacancy().company" [size]="48" [logo]="logo()" />
      <div>
        <h3>{{ vacancy().role }}</h3>
        <p>{{ companyName() }}<app-place [location]="vacancy()" lead=", " /></p>
      </div>
      <div class="similar"><ng-content select="[similar]" /></div>
    </div>
    @if (rejecting()) {
      <app-reason-picker
        [reasons]="reasons()"
        (chosen)="reason.emit($event)"
        (cancelled)="cancelled.emit()"
      />
    } @else {
      <div class="actions">
        @if (outcome(); as done) {
          <p class="state-note" role="note">
            @if (done.kind === 'applied') {
              <app-status-icon kind="ok" [label]="t().prepare.pane.applied" />
              <span
                ><b>{{ t().prepare.appliedToday }}</b
                >{{ ' '
                }}<a class="link" routerLink="/applied" [queryParams]="{ vacancy: vacancy().id }">{{
                  t().prepare.pane.applied
                }}</a
                >{{ ' ' }}{{ t().prepare.pane.appliedShows }}.</span
              >
            } @else {
              <app-status-icon kind="idle" [label]="t().prepare.pane.rejected" />
              <span
                ><b>{{ outcomeLine() }}</b> {{ rejectedWhere() }}</span
              >
            }
          </p>
        } @else if (list() === 'apply') {
          <button type="button" class="btn primary" (click)="markApplied.emit()">
            {{ t().review.actions.markApplied }}
          </button>
        }
        @if (!outcome() && list() !== 'closed') {
          <button type="button" class="btn" (click)="reject.emit()">
            {{ t().review.actions.reject }} <kbd>x</kbd>
          </button>
        }
        <button type="button" class="btn" (click)="open.emit()">
          {{ t().review.actions.open }} <kbd>o</kbd>
        </button>
      </div>
    }

    @if (list() === 'closed') {
      <section>
        <p class="state-note" role="note">
          <app-status-icon kind="warn" [label]="t().prepare.pane.closed" />
          <span
            ><b>{{ t().prepare.pane.closedBy }}</b
            >{{ t().prepare.pane.closedText(closedDay(), wasBefore()) }}</span
          >
        </p>
      </section>
    } @else if (!outcome()) {
      <p class="next">
        {{ t().prepare.pane.shortlistedOn(day('shortlisted'), was()) }}
        <b>{{ t().prepare.pane.sendYourself }}</b>{{ t().prepare.pane.thenMark }}
      </p>
    }
    @if (list() === 'closed') {
      <ng-container [ngTemplateOutlet]="vacancyPart" />
    } @else {
      <div class="tabs" role="tablist" [attr.aria-label]="t().prepare.pane.tabs">
        @for (item of tabs(); track item.id) {
          <button
            type="button"
            role="tab"
            [id]="'prepare-tab-' + item.id"
            [attr.aria-selected]="item.id === tab()"
            [attr.aria-controls]="'prepare-panel-' + item.id"
            [tabIndex]="item.id === tab() ? 0 : -1"
            (click)="tab.set(item.id)"
            (keydown)="onTabKey($event)"
          >
            {{ item.name }}
          </button>
        }
      </div>
      <div
        role="tabpanel"
        [id]="'prepare-panel-' + tab()"
        [attr.aria-labelledby]="'prepare-tab-' + tab()"
      >
        @if (tab() === 'cv') {
          <app-cv-fit [vacancyId]="vacancy().id" (refused)="adviceRefused.emit($event)" />
        } @else {
          <ng-container [ngTemplateOutlet]="vacancyPart" />
        }
      </div>
    }

    <ng-template #placeFact>
      <app-place
        [location]="vacancy()"
        mode="fact"
        [link]="placeLink()"
        (opened)="openPlace.emit($event)"
      />
    </ng-template>
    <ng-template #vacancyPart>
      <section>
        <app-fact-grid [facts]="facts()" />
      </section>

      @if (vacancy().rating; as rating) {
        <section>
          <app-rating-why
            [title]="bandTitle(rating.group)"
            [note]="bandNote()"
            [score]="rating.score"
            [band]="rating.group"
            [breakdown]="breakdown()"
            [chips]="chips()"
            [quoted]="quoted()"
            [summary]="rating.summary || null"
            (reveal)="text()?.reveal($event)"
          />
          @for (flag of redFlags(); track $index) {
            <app-red-flag [fact]="flag.fact" [source]="flag.source" [date]="flag.date" />
          }
        </section>
      }

      <section>
        <h4>
          {{ t().review.company }}<small>{{ t().review.companyBrief }}</small>
        </h4>
        <app-company-card
          [brief]="company()?.shortBrief?.text ?? null"
          [reviews]="reviews()"
          [interviewStyle]="interview()"
        />
      </section>
      <section>
        <h4>{{ t().review.vacancyText }}</h4>
        <app-vacancy-text
          [text]="vacancy().text"
          [minuses]="minuses()"
          [translation]="vacancy().translation"
        />
      </section>
    </ng-template>
  `,
  styles: `
    :host {
      display: block;
    }
    .pane-head {
      display: grid;
      grid-template-columns: 48px minmax(0, 1fr) auto;
      column-gap: 14px;
      align-items: center;
    }
    .similar:empty {
      display: none;
    }
    @media (max-width: 599px) {
      .pane-head {
        grid-template-columns: 48px minmax(0, 1fr);
        row-gap: 12px;
      }
      .similar {
        grid-column: 1 / -1;
      }
    }
    h3 {
      margin: 0;
      font-size: var(--t-title);
      font-weight: 500;
      line-height: 1.25;
    }
    .pane-head p {
      margin: 0;
      color: var(--muted);
    }
    .tabs {
      display: flex;
      gap: 4px;
      margin-top: 22px;
      border-bottom: 1px solid var(--line);
    }
    [role='tab'] {
      margin-bottom: -1px;
      padding: 8px 12px;
      border: 0;
      border-bottom: 2px solid transparent;
      background: none;
      color: var(--muted);
      font: inherit;
      font-size: var(--t-body);
      cursor: pointer;
    }
    [role='tab'][aria-selected='true'] {
      border-bottom-color: var(--accent);
      color: var(--text);
      font-weight: 500;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-top: 18px;
    }
    section {
      margin-top: 26px;
      max-width: 720px;
    }
    h4 {
      margin: 0 0 10px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h4 small {
      margin-left: 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
    app-red-flag {
      display: block;
      margin-top: 12px;
    }
    .next {
      margin: 18px 0 0;
      max-width: 68ch;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .next b,
    .state-note b {
      color: var(--text);
      font-weight: 500;
    }
    .next code {
      white-space: nowrap;
    }
    .state-note {
      display: flex;
      flex-basis: 100%;
      gap: 10px;
      align-items: flex-start;
      margin: 0;
      padding: 10px 12px;
      border-radius: var(--r-m);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-body);
    }
    .state-note app-status-icon {
      margin-top: 1px;
    }
    .link {
      display: inline;
      padding: 0;
      border: 0;
      background: none;
      color: var(--text);
      font: inherit;
      font-weight: 500;
      text-decoration: underline;
      cursor: pointer;
    }
  `,
})
export class PreparePane {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly vacancy = input.required<VacancyDetail>();
  /** The company with its brief; `null` while it is read or for a hidden employer. */
  readonly company = input<Company | null>(null);
  /** The company's logo, once the company is read; `null` for the initials. */
  protected readonly logo = computed(() => {
    const company = this.company();
    return company?.logo ? logoAddress(company.id) : null;
  });
  /** The criteria version the vacancy was rated by; `null` while it is read or when it is gone. */
  readonly version = input<CriteriaVersion | null>(null);
  /** Source names by id. */
  readonly sourceNames = input<Readonly<Record<string, string>>>({});
  /** The address of a place in Settings → Places; the Location fact names its places as text without it. */
  readonly placeLink = input<((placeId: string) => string) | null>(null);

  /** The list the vacancy is shown in: it decides the actions and the sentence of the application. */
  readonly list = input.required<PrepareListId>();
  /** What this visit did with the vacancy; `null` while it waits. */
  readonly outcome = input<PrepareOutcome | null>(null);
  /** The reason picker stands instead of the actions. */
  readonly rejecting = input(false);
  readonly reasons = input<readonly RejectReason[]>([]);

  /** The open tab of a list with a CV part, picked by a click or an arrow key; Closed shows the vacancy without tabs. */
  readonly tab = model<PrepareTab>('cv');
  protected readonly tabs = computed(() => {
    const words = this.t().prepare.pane;
    return [
      { id: 'cv' as const, name: words.tabCv },
      { id: 'vacancy' as const, name: words.tabVacancy },
    ];
  });

  /** Left and right move between the two tabs and take the focus along. */
  protected onTabKey(event: KeyboardEvent): void {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const next: PrepareTab = this.tab() === 'cv' ? 'vacancy' : 'cv';
    this.tab.set(next);
    const tablist = (event.currentTarget as HTMLElement).parentElement;
    tablist?.querySelector<HTMLElement>('#prepare-tab-' + next)?.focus();
  }

  /** Asks to open the Vacancy screen. */
  readonly open = output();
  /** Mark applied, on To apply; the page asks first. */
  readonly markApplied = output();
  /** Reject or `x`: opens the reason picker. */
  readonly reject = output();
  /** The key of the reason picked. */
  readonly reason = output<string>();
  readonly cancelled = output();
  /** A place of the Location fact was clicked: the page opens it in Settings → Places. */
  readonly openPlace = output<string>();
  /** The recommendations were refused for the status: the vacancy changed elsewhere. */
  readonly adviceRefused = output<string>();

  /** `Why Green`, the band in words of the catalog. */
  protected bandTitle(group: string): string {
    const w = this.t().review;
    return w.why(w.lists[group] ?? w.group(group));
  }
  protected readonly text = viewChild(VacancyText);
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');

  /** The status of an old preparation of the agent; empty for a shortlisted vacancy. */
  protected readonly was = computed(() => {
    const status = this.vacancy().status;
    return status === 'preparing' || status === 'prepared' ? status : '';
  });
  protected readonly closedDay = computed(() =>
    dayOf(this.i18n.formats(), this.vacancy(), 'closed'),
  );
  protected readonly wasBefore = computed(() => closedFrom(this.t().prepare, this.vacancy()));
  protected readonly outcomeLine = computed(() => {
    const done = this.outcome();
    return done ? outcomeText(this.t().prepare, done) : '';
  });
  /** Where a rejected vacancy went: back to Review → Rejected before the agent started, nowhere after. */
  protected readonly rejectedWhere = computed(() => {
    const done = this.outcome();
    return done?.kind === 'rejected' && done.started
      ? this.t().prepare.pane.notBack
      : this.t().prepare.pane.keptInRejected;
  });
  protected day(status: string): string {
    return dayOf(this.i18n.formats(), this.vacancy(), status);
  }

  protected readonly companyName = computed(
    () => this.vacancy().company ?? this.t().shared.hiddenEmployer,
  );
  protected readonly facts = computed(() =>
    vacancyFacts(
      { t: this.t(), f: this.i18n.formats() },
      this.vacancy(),
      (id) => this.sourceNames()[id] ?? id,
      this.placeFact(),
    ),
  );
  protected readonly bandNote = computed(() => {
    const rating = this.vacancy().rating;
    return rating ? bandRule(this.t().shared.score.range, this.version(), rating.group) : null;
  });
  protected readonly chips = computed(() =>
    ratingChips(this.i18n.t().shared, this.vacancy(), this.version()),
  );
  protected readonly breakdown = computed(() =>
    ratingBreakdown(this.i18n.t().shared, this.vacancy(), this.version()),
  );
  protected readonly minuses = computed((): MinusMark[] => {
    const rules = this.chips().flatMap((chip) =>
      chip.n === undefined ? [] : [{ n: chip.n, text: chip.text }],
    );
    return minusMarks(this.vacancy().rating?.minusQuotes ?? [], rules);
  });
  protected readonly quoted = computed(() => new Set(this.minuses().map((mark) => mark.n)));
  protected readonly redFlags = computed(() =>
    recentRedFlags(this.company()?.redFlags ?? [], new Date()),
  );
  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.company()),
  );
  protected readonly interview = computed(() => {
    const style = this.company()?.interviewStyle;
    return style && style !== 'unknown' ? style : null;
  });
}
