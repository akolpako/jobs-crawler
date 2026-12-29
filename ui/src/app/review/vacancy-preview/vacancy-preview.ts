import { Component, computed, inject, input, output, TemplateRef, viewChild } from '@angular/core';
import { Company } from '../../api/company';
import { FlagText, Rejection, RejectReason, ReviewRow } from '../../api/review';
import { Pill } from '../../shared/pill/pill';
import { VacancyDetail } from '../../api/vacancy';
import { Chip, ChipText } from '../../shared/chip/chip';
import type { Catalog } from '../../i18n/en';
import { markHint, systemFlagLabel } from '../../shared/mark-words';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { CompanyCard } from '../../shared/company-card/company-card';
import { FactGrid } from '../../shared/fact-grid/fact-grid';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { PlaceName } from '../../shared/place/place';
import { ReasonPicker } from '../../shared/reason-picker/reason-picker';
import { RedFlag } from '../../shared/red-flag/red-flag';
import { minusHint } from '../../shared/red-flag/red-flag-rule';
import { chipText, JudgedRule, Score, scoreBreakdown } from '../../shared/score/score';
import { MinusMark, minusMarks, VacancyText } from '../../shared/vacancy-text/vacancy-text';
import { shortDay, vacancyFacts } from '../review-view';
import { Formats, I18n } from '../../i18n/i18n';
import { WriteControl } from '../../shared/writes';

/** The list a previewed row belongs to. */
export interface PreviewList {
  readonly key: string;
  readonly name: string;
  readonly rule: string;
}

/**
 * What the pane offers for its row: `open` to decide it, `decided` for a row decided in this visit (`undo` when the
 * decision can be taken back), `rejected` for a row of the list of rejected vacancies. `key` is set when `u` does what
 * the button of the pane does, so the button names the key.
 */
export type PreviewState =
  | { readonly kind: 'open' }
  | {
      readonly kind: 'decided';
      readonly text: string;
      readonly undo: boolean;
      readonly key?: boolean;
    }
  | { readonly kind: 'rejected'; readonly rejection: Rejection; readonly key?: boolean };

/** What the watch button of an open row does; `null` when the row has none. */
export type WatchAction = 'watch' | 'unwatch' | null;

/**
 * `4.1 of 5, 86 reviews on kununu`; `null` without a rating, when the brief itself says the reviews were not checked.
 */
export function reviewsText(t: Catalog, f: Formats, company: Company | null): string | null {
  const rating = company?.rating;
  if (!rating) return null;
  return t.review.reviews(f.number(rating.value), rating.reviews, rating.source);
}

/**
 * The selected vacancy of a Review list: actions, facts, why it is in its band (score and its parts), company and text. `compact` is the
 * short version inside an expanded row: actions, facts and why, without the head, company and text. The menu of
 * similar postings is projected into the head (`[similar]`), and above the actions when compact.
 */
@Component({
  selector: 'app-vacancy-preview',
  imports: [
    CompanyAvatar,
    FactGrid,
    Chip,
    RedFlag,
    CompanyCard,
    VacancyText,
    ReasonPicker,
    Score,
    PlaceName,
    Pill,
    LoadProblem,
    WriteControl,
  ],
  template: `
    <div class="top" [class.compact]="compact()">
      @if (!compact()) {
        <div class="pane-head">
          <app-company-avatar [name]="row().company" [size]="48" [logo]="logo()" />
          <div>
            <h3>{{ row().role }}</h3>
            <p>{{ companyName() }}</p>
            @if (companyWatched()) {
              <app-pill class="watch-badge" [text]="t().review.companyWatched" tone="neutral" />
            }
          </div>
        </div>
      }
      <ng-content select="[similar]" />
    </div>
    @if (rejecting()) {
      <app-reason-picker
        [reasons]="reasons()"
        [busy]="busy()"
        (chosen)="reason.emit($event)"
        (cancelled)="cancelled.emit()"
      />
    } @else {
      @switch (state().kind) {
        @case ('decided') {
          <p class="decided">{{ decidedText() }}</p>
          <div class="actions">
            @if (undoable()) {
              <button type="button" class="btn primary" [appWrite]="busy()" (click)="back.emit()">
                {{ t().review.actions.undo }}
                @if (keyed()) {
                  <kbd aria-hidden="true">u</kbd>
                }
              </button>
            }
            <button type="button" class="btn" (click)="open.emit()">
              {{ t().review.actions.open }} <kbd aria-hidden="true">o</kbd>
            </button>
          </div>
        }
        @case ('rejected') {
          <p class="decided">{{ rejectedText() }}</p>
          <div class="actions">
            @if (!prepared()) {
              <button type="button" class="btn primary" [appWrite]="busy()" (click)="back.emit()">
                {{ t().review.actions.backToReview }}
                @if (keyed()) {
                  <kbd aria-hidden="true">u</kbd>
                }
              </button>
            }
            <button type="button" class="btn" (click)="open.emit()">
              {{ t().review.actions.open }} <kbd aria-hidden="true">o</kbd>
            </button>
          </div>
        }
        @default {
          <div class="actions">
            <button
              type="button"
              class="btn primary"
              [appWrite]="busy()"
              (click)="shortlist.emit()"
            >
              {{ t().review.actions.shortlist }} <kbd aria-hidden="true">s</kbd>
            </button>
            <button type="button" class="btn" (click)="reject.emit()">
              {{ t().review.actions.reject }} <kbd aria-hidden="true">x</kbd>
            </button>
            @switch (watchAction()) {
              @case ('watch') {
                <button type="button" class="btn" [appWrite]="busy()" (click)="watch.emit()">
                  {{ t().review.actions.watch }} <kbd aria-hidden="true">w</kbd>
                </button>
              }
              @case ('unwatch') {
                <button type="button" class="btn" [appWrite]="busy()" (click)="unwatch.emit()">
                  {{ t().review.actions.unwatch }} <kbd aria-hidden="true">w</kbd>
                </button>
              }
            }
            <button type="button" class="btn" (click)="open.emit()">
              {{ t().review.actions.open }} <kbd aria-hidden="true">o</kbd>
            </button>
          </div>
        }
      }
    }

    <ng-template #placeFact>
      <app-place
        [location]="row()"
        mode="fact"
        [link]="placeLink()"
        (opened)="openPlace.emit($event)"
      />
    </ng-template>
    <section class="why">
      <!-- Compact, it sits under a row of the list that shows the score already, and has no title of its own. -->
      @if (!compact()) {
        <h4>
          {{ t().review.why(list().name, list().key) }}
          @if (row().score !== null && row().group) {
            <app-score
              [score]="row().score!"
              [band]="row().group!"
              [breakdown]="breakdown() || null"
              reach
            />
          }
        </h4>
      }
      @if (row().plus.length + row().minus.length > 0) {
        <div class="chips">
          @for (rule of plusChips(); track rule.n) {
            <app-chip kind="plus" [text]="rule.name" [hint]="rule.text" touch />
          }
          @for (rule of minusChips(); track rule.n) {
            <app-chip
              kind="minus"
              touch
              [text]="rule.name"
              [hint]="rule.text"
              [action]="quoted().has(rule.n) ? t().shared.chip.showInText : null"
              (pressed)="text()?.reveal(rule.n)"
            />
          }
        </div>
      }
      @if (flags().length > 0) {
        <div class="chips">
          @for (flag of flags(); track $index) {
            <app-chip [kind]="flag.kind" [text]="flag.text" [hint]="flag.hint" touch />
          }
        </div>
      }
      @for (flag of row().redFlags; track $index) {
        <app-red-flag [fact]="flag.fact" [source]="flag.source" [date]="flag.date" />
      }
    </section>
    <section>
      <app-fact-grid [facts]="facts()" [inline]="compact()" />
    </section>
    @if (compact() && row().summary; as summary) {
      <p class="summary">{{ summary }}</p>
    }

    @if (!compact()) {
      @if (brief(); as text) {
        <section>
          <h4>
            {{ t().review.company }}
          </h4>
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
        @if (detail(); as vacancy) {
          <app-vacancy-text
            [text]="vacancy.text"
            [minuses]="minuses()"
            [translation]="vacancy.translation"
          />
        } @else if (detailProblem(); as message) {
          <app-load-problem [text]="message" (retried)="detailRetried.emit()" />
        } @else {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </section>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    /* Short, under a row of a phone: the actions first, then the menu of similar postings. */
    :host(.compact) {
      display: flex;
      flex-direction: column;
    }
    :host(.compact) .top {
      order: 1;
      margin-top: 8px;
    }
    :host(.compact) > section,
    :host(.compact) > .summary {
      order: 2;
    }
    .top {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .top > .pane-head {
      flex: 1;
      min-width: 0;
    }
    .pane-head {
      display: grid;
      grid-template-columns: 48px minmax(0, 1fr);
      column-gap: 14px;
      align-items: center;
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
    .watch-badge {
      margin-top: 6px;
    }
    .decided {
      margin: 18px 0 0;
      padding: 10px 12px;
      border-radius: var(--r-m);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-body);
    }
    :host(.compact) .decided {
      margin-top: 4px;
    }
    .decided + .actions {
      margin-top: 12px;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-top: 18px;
    }
    :host(.compact) .actions {
      margin-top: 4px;
    }
    section {
      margin-top: 32px;
      max-width: 720px;
    }
    :host(.compact) section {
      margin-top: 14px;
    }
    h4 {
      margin: 0 0 8px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    h4 small {
      margin-left: 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    .chips + .chips {
      margin-top: 8px;
    }
    /* A chip only opens its bubble or shows its quote: on a phone a finger reaches it in rows 40px apart. */
    @media (max-width: 899px) {
      .chips {
        gap: 16px 6px;
        padding-block: 8px;
      }
      .chips + .chips {
        margin-top: 8px;
      }
    }
    .why h4 {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    :host(.compact) .why {
      margin-top: 4px;
    }
    .summary {
      margin: 10px 0 0;
      max-width: 68ch;
    }
    app-red-flag {
      display: block;
      margin-top: 12px;
    }
    .note {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
  `,
  host: { '[class.compact]': 'compact()' },
})
export class VacancyPreview {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly row = input.required<ReviewRow>();
  /** The company's logo; `null` for the initials. */
  readonly logo = input<string | null>(null);
  readonly list = input.required<PreviewList>();
  /** The vacancy with its text; `null` while it is read. */
  readonly detail = input<VacancyDetail | null>(null);
  /** Why the vacancy could not be read; `null` while it is read or once it is. */
  readonly detailProblem = input<string | null>(null);
  /** The company with its brief; `null` while it is read or for a hidden employer. */
  readonly company = input<Company | null>(null);
  /** Why the company could not be read; `null` while it is read or once it is. */
  readonly companyProblem = input<string | null>(null);
  readonly reasons = input.required<readonly RejectReason[]>();
  /** The reason picker replaces the actions. */
  readonly rejecting = input(false);
  /** A request on the vacancy is in flight: its write buttons take no press. */
  readonly busy = input(false);
  readonly state = input<PreviewState>({ kind: 'open' });
  /** The watch button of an open row. */
  readonly watchAction = input<WatchAction>(null);
  readonly compact = input(false);
  /** Source names by id. */
  readonly sourceNames = input<Readonly<Record<string, string>>>({});
  /** The address of a place in Settings → Places; the Location fact names its places as text without it. */
  readonly placeLink = input<((placeId: string) => string) | null>(null);

  readonly shortlist = output();
  readonly reject = output();
  readonly watch = output();
  readonly unwatch = output();
  readonly open = output();
  /** The key of the chosen reason. */
  readonly reason = output<string>();
  readonly cancelled = output();
  /** Takes the decision of this visit back, or sends a rejected vacancy back to Review. */
  readonly back = output();
  /** Retry of a vacancy that could not be read. */
  readonly detailRetried = output();
  /** Retry of a company that could not be read. */
  readonly companyRetried = output();
  /** A place of the Location fact was clicked: the page opens it in Settings → Places. */
  readonly openPlace = output<string>();

  /** The badge of a vacancy on the watch list whose company is watched too; none on a vacancy of a band. */
  protected readonly companyName = computed(
    () => this.row().company ?? this.t().shared.hiddenEmployer,
  );
  protected readonly companyWatched = computed(
    () => this.row().watched && this.row().companyWatched,
  );
  protected readonly decidedText = computed(() => {
    const state = this.state();
    return state.kind === 'decided' ? state.text : '';
  });
  protected readonly undoable = computed(() => {
    const state = this.state();
    return state.kind === 'decided' && state.undo;
  });
  protected readonly keyed = computed(() => {
    const state = this.state();
    return state.kind !== 'open' && state.key === true;
  });
  protected readonly prepared = computed(() => {
    const state = this.state();
    return state.kind === 'rejected' && state.rejection.prepared;
  });
  protected readonly rejectedText = computed(() => {
    const state = this.state();
    if (state.kind !== 'rejected') return '';
    const w = this.t().review;
    const day = shortDay(this.i18n.formats(), state.rejection.at);
    const said = w.rejectedOn(state.rejection.label.toLowerCase(), day);
    return `${said} ${state.rejection.prepared ? w.rejectedPrepared : w.rejectedBack}`;
  });
  protected readonly text = viewChild(VacancyText);

  /** The quotes of the row's minuses, with the texts of their rules; none in the compact version. */
  protected readonly minuses = computed((): MinusMark[] => {
    const detail = this.detail();
    if (this.compact() || detail?.id !== this.row().id) return [];
    return minusMarks(detail.rating?.minusQuotes ?? [], this.row().minus);
  });
  protected readonly quoted = computed(() => new Set(this.minuses().map((mark) => mark.n)));
  /** The agent's marks (a hard rule's label, or its own words for `other`), then the server's flags. */
  protected readonly flags = computed(() =>
    this.row().flags.map((flag) => flagChip(this.i18n.t().shared.marks, flag)),
  );

  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');
  protected readonly facts = computed(() =>
    vacancyFacts(
      { t: this.t(), f: this.i18n.formats() },
      this.row(),
      (id) => this.sourceNames()[id] ?? id,
      this.placeFact(),
    ),
  );
  /** The short brief of the company; without one the pane has no company section. */
  protected readonly brief = computed(() => this.company()?.shortBrief?.text || null);
  protected readonly briefSources = computed(() => this.company()?.shortBrief?.sources ?? []);
  protected readonly briefSuggestions = computed(
    () => this.company()?.shortBrief?.searchSuggestions ?? [],
  );
  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.company()),
  );
  /**
   * The chips of a rule name what the text shows, or the rule's short name when the rater found nothing; the bubble quotes the rule as the user wrote it, but says the red flags
   * of the company for the minus of the company red flag.
   */
  protected readonly plusChips = computed(() => this.row().plus.map(ruleChip));
  protected readonly minusChips = computed(() => {
    const row = this.row();
    const redFlag = this.t().review.counts.redFlag;
    return row.minus.map((rule) => ({
      ...ruleChip(rule),
      text: minusHint(rule, row.redFlags, redFlag),
    }));
  });
  protected readonly breakdown = computed(() => {
    const row = this.row();
    return row.raw === null || row.score === null
      ? ''
      : scoreBreakdown(this.i18n.t().shared.score, row.plus, row.minus, row.raw, row.score);
  });
  protected readonly interview = computed(() => {
    const style = this.company()?.interviewStyle;
    return style && style !== 'unknown' ? style : null;
  });
}

function ruleChip(rule: JudgedRule): { n: number; name: string; text: string } {
  return { n: rule.n, name: chipText(rule, rule.found), text: rule.text };
}

/** A mark as `? <rule>` explained by the rule's `unclear` text, a server flag as a grey note. */
function flagChip(words: Catalog['shared']['marks'], flag: FlagText): ChipText {
  if (flag.system) {
    return {
      kind: 'system',
      text: systemFlagLabel(words, flag.key, flag.label),
      hint: words.systemHint,
    };
  }
  return { kind: 'mark', text: flag.label, hint: markHint(words, flag.key, flag.unclear) };
}
