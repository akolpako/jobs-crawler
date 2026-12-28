import {
  booleanAttribute,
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
import { HttpResourceRef } from '@angular/common/http';
import { CvFit } from '../../api/cv';
import { RouterLink } from '@angular/router';
import { REJECTED_LIST, RejectReason } from '../../api/review';
import { Company, logoAddress } from '../../api/company';
import { CriteriaVersion } from '../../api/criteria';
import { VacancyDetail } from '../../api/vacancy';
import { groupName } from '../../evaluate/group-name';
import { vacancyFacts } from '../../review/review-view';
import { reviewsText } from '../../review/vacancy-preview/vacancy-preview';
import { Chip } from '../../shared/chip/chip';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { CompanyCard } from '../../shared/company-card/company-card';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { FactGrid } from '../../shared/fact-grid/fact-grid';
import { PlaceName } from '../../shared/place/place';
import { ReasonPicker } from '../../shared/reason-picker/reason-picker';
import { RedFlag } from '../../shared/red-flag/red-flag';
import { Score } from '../../shared/score/score';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { MinusMark, minusMarks, VacancyText } from '../../shared/vacancy-text/vacancy-text';
import { ratingBreakdown, ratingChips, recentRedFlags } from '../../vacancy/vacancy-view';
import { CvFitPart } from '../cv/cv-fit';
import { PrepareListId } from '../prepare-lists';
import { dayOf, outcomeText, PrepareOutcome } from '../prepare-view';
import { I18n } from '../../i18n/i18n';
import { WriteControl } from '../../shared/writes';

/** The tabs of the pane: the CV for this vacancy with its recommendations, or the vacancy itself. */
export type PrepareTab = 'cv' | 'vacancy';

/**
 * The selected vacancy of a Prepare list, as the Review pane: the head with the company and the menu of similar
 * postings (`[similar]`), the actions, then two tabs: the CV for this vacancy with its recommendations, and the vacancy
 * (why it is in its band with the score in the heading, the facts, the company and the text). Without a CV that can
 * be read, and in Closed, where nothing is sent, it shows the vacancy without tabs. The day the vacancy was
 * shortlisted or closed is in the bubble of the score. A vacancy decided in this visit says what was done and where
 * it is now instead of the actions. `inline` is the pane under its row on a phone: the row names the role already,
 * so the heading is there for screen readers only.
 */
@Component({
  selector: 'app-prepare-pane',
  imports: [
    WriteControl,
    NgTemplateOutlet,
    RouterLink,
    Chip,
    CompanyAvatar,
    CompanyCard,
    LoadProblem,
    CvFitPart,
    FactGrid,
    PlaceName,
    ReasonPicker,
    RedFlag,
    Score,
    StatusIcon,
    VacancyText,
  ],
  host: { '[class.inline]': 'inline()' },
  template: `
    @let w = t().prepare.pane;
    <div class="top">
      @if (!inline()) {
        <div class="pane-head">
          <app-company-avatar [name]="vacancy().company" [size]="48" [logo]="logo()" />
          <div>
            <h3>{{ vacancy().role }}</h3>
            <p>{{ companyName() }}</p>
          </div>
        </div>
      } @else {
        <h3 class="sr-only">{{ vacancy().role }}</h3>
      }
      <div class="similar"><ng-content select="[similar]" /></div>
    </div>
    @if (rejecting()) {
      <app-reason-picker
        [reasons]="reasons()"
        [busy]="busy()"
        (chosen)="reason.emit($event)"
        (cancelled)="cancelled.emit()"
      />
    } @else {
      <div class="actions">
        @if (outcome(); as done) {
          <p class="state-note" role="note">
            <app-status-icon
              [kind]="done.kind === 'applied' ? 'ok' : 'idle'"
              [label]="done.kind === 'applied' ? w.applied : w.rejected"
            />
            <span>{{ outcomeLine() }}</span>
          </p>
          @if (done.kind === 'applied') {
            <a class="btn" routerLink="/applied" [queryParams]="{ vacancy: vacancy().id }">{{
              w.showInApplied
            }}</a>
          } @else if (!done.started) {
            <a class="btn" routerLink="/review" [queryParams]="{ list: rejectedList }">{{
              w.showInRejected
            }}</a>
          }
        } @else if (list() === 'apply') {
          <button
            type="button"
            class="btn primary"
            [appWrite]="busy()"
            (click)="markApplied.emit()"
          >
            {{ t().review.actions.markApplied }}
          </button>
          <button type="button" class="btn" [appWrite]="busy()" (click)="reject.emit()">
            {{ t().review.actions.reject }} <kbd aria-hidden="true">x</kbd>
          </button>
        }
        <button type="button" class="btn" (click)="open.emit()">
          {{ t().review.actions.open }} <kbd aria-hidden="true">o</kbd>
        </button>
      </div>
    }

    @if (tabbed()) {
      <div class="tabs" role="tablist" [attr.aria-label]="w.tabs">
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
        class="panel"
        role="tabpanel"
        [id]="'prepare-panel-' + tab()"
        [attr.aria-labelledby]="'prepare-tab-' + tab()"
      >
        @if (tab() === 'cv') {
          <app-cv-fit
            [vacancyId]="vacancy().id"
            [fitRead]="fitRead()"
            (refused)="adviceRefused.emit($event)"
          />
        } @else {
          <ng-container [ngTemplateOutlet]="vacancyPart" />
        }
      </div>
    } @else {
      <div class="panel"><ng-container [ngTemplateOutlet]="vacancyPart" /></div>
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
      @if (vacancy().rating; as rating) {
        <section class="why">
          <h4>
            {{ t().review.why(bandName(rating.group), rating.group) }}
            @if (rating.score !== null) {
              <app-score
                [score]="rating.score"
                [band]="rating.group"
                [breakdown]="scoreTip()"
                reach
              />
            }
          </h4>
          @if (chips().length > 0) {
            <div class="chips">
              @for (chip of chips(); track $index) {
                <app-chip
                  touch
                  [kind]="chip.kind"
                  [text]="chip.text"
                  [hint]="chip.hint"
                  [action]="
                    chip.n !== undefined && quoted().has(chip.n) ? t().shared.chip.showInText : null
                  "
                  (pressed)="text()?.reveal(chip.n!)"
                />
              }
            </div>
          }
          @for (flag of redFlags(); track $index) {
            <app-red-flag [fact]="flag.fact" [source]="flag.source" [date]="flag.date" />
          }
        </section>
      }
      <section>
        <app-fact-grid [facts]="facts()" [inline]="inline()" />
      </section>
      @if (brief(); as text) {
        <section>
          <h4>{{ t().review.company }}</h4>
          <app-company-card
            [brief]="text"
            [sources]="briefSources()"
            [suggestions]="briefSuggestions()"
            [reviews]="reviews()"
            [interviewStyle]="interview()"
            short
          />
        </section>
      } @else if (companyProblem(); as message) {
        <section>
          <h4>{{ t().review.company }}</h4>
          <app-load-problem [text]="message" (retried)="companyRetried.emit()" />
        </section>
      }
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
    .top {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .pane-head {
      display: grid;
      flex: 1;
      grid-template-columns: 48px minmax(0, 1fr);
      column-gap: 14px;
      align-items: center;
      min-width: 0;
    }
    .similar:empty {
      display: none;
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
    .actions {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin-top: 18px;
    }
    a.btn {
      text-decoration: none;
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
    section {
      max-width: 720px;
      margin-top: 32px;
    }
    .panel > section:first-child {
      margin-top: 24px;
    }
    h4 {
      margin: 0 0 8px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .why h4 {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    app-red-flag {
      display: block;
      margin-top: 12px;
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
      font-size: var(--t-body);
    }
    .state-note app-status-icon {
      margin-top: 1px;
    }
    /* On a phone the pane opens under its row, which names the role and the company: the actions come first, then
       the menu of similar postings. */
    :host(.inline) {
      display: flex;
      flex-direction: column;
    }
    :host(.inline) .top {
      order: 1;
      margin-top: 8px;
    }
    :host(.inline) .top:has(.similar:empty) {
      display: none;
    }
    :host(.inline) .tabs,
    :host(.inline) .panel {
      order: 2;
    }
    :host(.inline) .actions {
      margin-top: 4px;
    }
    :host(.inline) section {
      margin-top: 20px;
    }
    @media (max-width: 899px) {
      [role='tab'] {
        min-height: 40px;
      }
      .chips {
        gap: 16px 6px;
        padding-block: 8px;
      }
    }
  `,
})
export class PreparePane {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly rejectedList = REJECTED_LIST;
  readonly vacancy = input.required<VacancyDetail>();
  /** The company with its brief; `null` while it is read or for a hidden employer. */
  readonly company = input<Company | null>(null);
  /** Why the company could not be read; `null` while it is read or once it is. */
  readonly companyProblem = input<string | null>(null);
  /** Retry of a company that could not be read. */
  readonly companyRetried = output();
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

  /** The list the vacancy is shown in: it decides the actions. */
  readonly list = input.required<PrepareListId>();
  /** There is a CV with text to compare the vacancy with: the pane has the tab of the CV. */
  readonly cvReadable = input(true);
  /** The page's read of the CV for this vacancy, which it waits for; none for a read of the tab's own. */
  readonly fitRead = input<HttpResourceRef<CvFit | undefined>>();
  /** Under its row on a phone. */
  readonly inline = input(false, { transform: booleanAttribute });
  /** What this visit did with the vacancy; `null` while it waits. */
  readonly outcome = input<PrepareOutcome | null>(null);
  /** The reason picker stands instead of the actions. */
  readonly rejecting = input(false);
  /** A decision on the vacancy is asked or in flight: Mark applied, Reject and the reasons take no press. */
  readonly busy = input(false);
  readonly reasons = input<readonly RejectReason[]>([]);

  /** The open tab, picked by a click or an arrow key. */
  readonly tab = model<PrepareTab>('cv');
  protected readonly tabbed = computed(() => this.list() !== 'closed' && this.cvReadable());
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

  protected readonly text = viewChild(VacancyText);
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');

  /** `Green`, the band in words of the catalog. */
  protected bandName(group: string): string {
    return groupName(this.t(), group);
  }
  protected readonly outcomeLine = computed(() => {
    const done = this.outcome();
    return done ? outcomeText(this.t().prepare, done) : '';
  });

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
  protected readonly chips = computed(() =>
    ratingChips(this.i18n.t().shared, this.vacancy(), this.version()),
  );
  /** When it was shortlisted or closed, then what the score is summed from. */
  protected readonly scoreTip = computed(() => {
    const w = this.t().prepare.pane;
    const closed = this.list() === 'closed';
    const day = dayOf(this.i18n.formats(), this.vacancy(), closed ? 'closed' : 'shortlisted');
    const when = day ? (closed ? w.closedOn(day) : w.shortlistedOn(day)) : null;
    const breakdown = ratingBreakdown(this.i18n.t().shared, this.vacancy(), this.version());
    return [when, breakdown].filter((part) => !!part).join(' ') || null;
  });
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
  protected readonly brief = computed(() => this.company()?.shortBrief?.text || null);
  protected readonly briefSources = computed(() => this.company()?.shortBrief?.sources ?? []);
  protected readonly briefSuggestions = computed(
    () => this.company()?.shortBrief?.searchSuggestions ?? [],
  );
  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.company()),
  );
  protected readonly interview = computed(() => {
    const style = this.company()?.interviewStyle;
    return style && style !== 'unknown' ? style : null;
  });
}
