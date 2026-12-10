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
import { StageHint } from '../shared/stage-hint/stage-hint';
import { FilteredView } from './filtered-view';
import { RatedView } from './rated-view';
import { EvaluationRunsView } from './runs-view';
import { SkippedView } from './skipped-view';
import { WaitingView } from './waiting-view';

export type EvaluateView = 'filtered' | 'rated' | 'waiting' | 'skipped' | 'runs';
const VIEWS: readonly EvaluateView[] = ['filtered', 'rated', 'waiting', 'skipped', 'runs'];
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
    ScreenNav,
    StageHint,
    FilteredView,
    RatedView,
    WaitingView,
    SkippedView,
    EvaluationRunsView,
  ],
  template: `
    <app-side-panel [title]="t().screens.evaluate">
      <app-screen-nav
        [label]="t().screens.evaluate"
        twoLevels
        [entries]="entries()"
        [selected]="selected()"
        (picked)="open($event)"
      />
      <app-stage-hint cards collapsible="evaluate" [title]="t().evaluate.hintTitle">
        <p>
          {{ t().evaluate.hintBefore }} <code>/jobs evaluate</code> {{ t().evaluate.hintAfter }}
        </p>
      </app-stage-hint>
    </app-side-panel>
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
      @case ('skipped') {
        <app-skipped-view />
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

  /** From the query; `filtered` when absent or unknown. */
  readonly view = input<string>();
  /** A hard filter key in `filtered`, a group key in `rated`; absent for all. */
  readonly key = input<string>();
  /** The current row: a vacancy, or a run in `runs`; absent for the first. */
  readonly id = input<string>();

  private readonly criteria = this.api.criteria();
  protected readonly groupName = groupName;

  protected readonly current = computed<EvaluateView>(() => {
    const view = this.view() as EvaluateView;
    return VIEWS.includes(view) ? view : 'filtered';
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
    const skipped = evaluate?.builtIn.skipped ?? 0;
    const t = this.t();
    const w = t.evaluate.nav;
    return [
      {
        id: 'filtered',
        name: w.filtered,
        short: w.filteredShort,
        count: evaluate?.filtered ?? null,
      },
      ...byCriterion.map(([key, n]): ScreenNavItem => ({
        id: `filtered:${key}`,
        name: keyLabel(key),
        count: n,
        level: 2,
      })),
      { id: 'rated', name: w.rated, count: evaluate?.rated ?? null },
      ...[...groups, WATCH_LIST].map((key): ScreenNavItem => ({
        id: `rated:${key}`,
        name: groupName(t, key),
        count: evaluate?.ratedByGroup[key] ?? null,
        level: 2,
        dot: BAND_DOTS[key],
      })),
      {
        id: 'waiting',
        name: w.waiting,
        short: w.waitingShort,
        count: evaluate?.waitingForAgent ?? null,
      },
      ...(skipped > 0 || this.current() === 'skipped'
        ? [
            {
              id: 'skipped',
              name: w.skipped,
              short: w.skippedShort,
              count: skipped,
              level: 2 as const,
            },
          ]
        : []),
      { label: w.history },
      { id: 'runs', name: w.runs, count: null },
    ];
  });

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
