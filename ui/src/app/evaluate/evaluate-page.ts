import { Component, computed, inject, input } from '@angular/core';
import { Router } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { BANDS } from '../api/criteria';
import { keyLabel } from '../shared/key-label';
import { I18n } from '../i18n/i18n';
import { WATCH_LIST } from '../api/review';
import { groupName } from './group-name';

export { groupName };
import { PipelineStore } from '../pipeline/pipeline-store';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { SidePanel } from '../shared/side-panel/side-panel';
import { Sheet } from '../shared/sheet/sheet';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { FilteredView } from './filtered-view';
import { RatedView } from './rated-view';
import { EvaluationRunsView } from './runs-view';
import { WaitingView } from './waiting-view';
import { shownOnce } from '../shared/shown-once';
import { EVALUATE_VIEWS, EvaluateView } from './evaluate-views';

/** The dot of a band among the chips on a phone. */
const BAND_DOTS: Readonly<Record<string, string>> = {
  green: 'var(--plus)',
  yellow: 'var(--yellow-fill)',
  red: 'var(--red)',
  [WATCH_LIST]: 'var(--faint)',
};

/**
 * The Evaluate stage: what the agent did. Filtered out by criterion, rated by band of the score, what waits for it and its
 * runs. Every view is a list and a pane. The view, its criterion or group and the current row are in the query
 * (`?view=filtered&key=language&id=…`).
 */
@Component({
  selector: 'app-evaluate-page',
  imports: [
    SidePanel,
    Sheet,
    ScreenNav,
    StageHint,
    FilteredView,
    RatedView,
    WaitingView,
    EvaluationRunsView,
  ],
  template: `
    <app-side-panel [title]="t().screens.evaluate">
      @if (shown()) {
        <app-screen-nav
          [label]="t().screens.evaluate"
          phoneMenu
          [entries]="entries()"
          [selected]="selected()"
          (picked)="open($event)"
        />
      }
      @if (shown()) {
        <app-stage-hint cards collapsible="evaluate" [title]="t().evaluate.hintTitle">
          <p>
            {{ t().evaluate.hintBefore }} <code>/jobs evaluate</code> {{ t().evaluate.hintAfter }}
            @if (pipeline.value()?.evaluate.builtIn.blockedBy !== 'by_agent') {
              {{ t().evaluate.hintBuiltIn }}
            }
          </p>
        </app-stage-hint>
      }
    </app-side-panel>
    @if (!shown()) {
      <app-sheet variant="one">
        <p class="note" role="status">{{ t().common.loading }}</p>
      </app-sheet>
    } @else {
      @switch (current()) {
        @case ('rated') {
          <app-rated-view
            [group]="key() ?? null"
            [groupName]="key() ? groupName(t(), key()!) : ''"
            [selected]="id() ?? null"
            (pick)="select($event)"
          />
        }
        @case ('waiting') {
          <app-waiting-view
            [stage]="pipeline.value()?.evaluate ?? null"
            [selected]="id() ?? null"
            (pick)="select($event)"
          />
        }
        @case ('runs') {
          <app-evaluation-runs-view [selected]="id() ?? null" (pick)="select($event)" />
        }
        @default {
          <app-filtered-view
            [criterion]="key() ?? null"
            [criteriaVersion]="criteriaVersion()"
            [selected]="id() ?? null"
            (pick)="select($event)"
          />
        }
      }
    }
  `,
  host: { class: 'screen' },
  styles: `
    p {
      margin: 0;
    }
  `,
})
export class EvaluatePage {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  protected readonly t = inject(I18n).t;
  protected readonly pipeline = inject(PipelineStore);

  /** From the query; `waiting` (To evaluate) when absent or unknown. */
  readonly view = input<string>();
  /** A hard filter key in `filtered`, a group key in `rated`; absent for all. */
  readonly key = input<string>();
  /** The current row: a vacancy, or a run in `runs`; absent for the first. */
  readonly id = input<string>();

  private readonly criteria = this.api.criteria();
  /** The lists with their counts and names come once the stage and the criteria answer, so nothing moves on a phone. */
  protected readonly shown = shownOnce(
    () => !this.pipeline.loading() && !this.criteria.isLoading(),
  );
  protected readonly groupName = groupName;

  /** The skipped vacancies are a mark inside To evaluate: an old link to their list opens it. */
  protected readonly current = computed<EvaluateView>(() => {
    const view = this.view() === 'skipped' ? 'waiting' : (this.view() as EvaluateView);
    return EVALUATE_VIEWS.includes(view) ? view : 'waiting';
  });
  protected readonly selected = computed(() => {
    const key = this.key();
    return key && (this.current() === 'filtered' || this.current() === 'rated')
      ? `${this.current()}:${key}`
      : this.current();
  });
  protected readonly criteriaVersion = computed(() =>
    this.criteria.hasValue() ? this.criteria.value().version : null,
  );

  protected readonly entries = computed<(ScreenNavItem | ScreenNavLabel)[]>(() => {
    const evaluate = this.pipeline.value()?.evaluate;
    const byCriterion = Object.entries(evaluate?.filteredByCriterion ?? {});
    const groups: readonly string[] = BANDS;
    const t = this.t();
    const w = t.evaluate.nav;
    return [
      {
        id: 'filtered',
        name: w.filtered,
        count: evaluate?.filtered || null,
        menuLabel: w.filteredByRule,
      },
      ...byCriterion.map(([key, n]): ScreenNavItem => ({
        id: `filtered:${key}`,
        name: this.ruleName(key),
        count: n || null,
        level: 2,
      })),
      { id: 'rated', name: w.rated, count: evaluate?.rated || null, menuLabel: w.ratedByBand },
      ...[...groups, WATCH_LIST].map((key): ScreenNavItem => ({
        id: `rated:${key}`,
        name: groupName(t, key),
        count: evaluate?.ratedByGroup[key] || null,
        level: 2,
        dot: BAND_DOTS[key],
      })),
      { id: 'waiting', name: w.waiting, count: evaluate?.waitingForAgent || null },
      { label: w.history },
      { id: 'runs', name: w.runs, count: null },
    ];
  });

  /** The name of a hard rule as the active criteria call it; the key in words for one they no longer have. */
  private ruleName(key: string): string {
    const criteria = this.criteria.hasValue() ? this.criteria.value() : null;
    return criteria?.hardRules.find((rule) => rule.key === key)?.label ?? keyLabel(key);
  }

  /** Makes a row current; the history keeps one entry per view, not per row. */
  protected select(id: string): void {
    void this.router.navigate(['/evaluate'], {
      queryParams: { id },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  protected open(id: string): void {
    const [view, key] = id.split(':');
    void this.router.navigate(['/evaluate'], { queryParams: { view, key: key ?? null } });
  }
}
