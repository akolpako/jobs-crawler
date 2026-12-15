import { Component, computed, inject, input, output, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Compare, CompareActions } from '../shared/compare/compare';
import { shownOnce } from '../shared/shown-once';
import { decisionDay, decisionNumbers, percent, verdictPill } from './duplicate-words';
import { PairAction, pairRequest, pairTie } from './pair-tie';
import { siteMarks } from './similar';
import { I18n } from '../i18n/i18n';

/**
 * Compare of two vacancies with what the user can do with them: reads the two texts, the group (for the tie of the
 * pair) and the journal of the pair, and sends Merge, Not a duplicate or Split. `changed` tells the page to read
 * again what it shows.
 */
@Component({
  selector: 'app-compare-host',
  imports: [Compare],
  template: `
    @if (answered()) {
      <app-compare
        [comparison]="comparison.hasValue() ? comparison.value() : null"
        [problem]="failed.message()"
        [sites]="sites()"
        [line]="line()"
        [actions]="actions()"
        [busy]="busy() || tie() === null"
        [done]="done()"
        (merged)="merge()"
        (kept)="keep()"
        (splitted)="split()"
        (retried)="failed.retry()"
        (closed)="closed.emit()"
      />
    }
  `,
})
export class CompareHost {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly pipeline = inject(PipelineStore);

  /** The vacancy Compare was opened from. */
  readonly base = input.required<string>();
  /** The other vacancy of the pair. */
  readonly other = input.required<string>();
  readonly closed = output();
  /** A merge, a split or a pair kept apart went through. */
  readonly changed = output();

  protected readonly comparison = this.api.comparison(() => ({
    id: this.base(),
    otherId: this.other(),
  }));
  private readonly related = this.api.related(() => this.base());
  private readonly decisions = this.api.duplicateDecisions(() => ({
    vacancyId: this.base(),
    otherId: this.other(),
  }));
  /** The entries as read; none while they load or failed to load. */
  private readonly decisionsEntries = computed(() =>
    this.decisions.hasValue() ? this.decisions.value() : [],
  );
  private readonly sources = this.api.sources();

  protected readonly busy = signal(false);
  protected readonly done = signal<string | null>(null);
  protected readonly sites = computed(() => siteMarks(readList(this.sources)));

  /** Stays once the texts answered, so a Retry does not close the dialog. */
  protected readonly answered = shownOnce(
    () => this.comparison.hasValue() || this.comparison.error() !== undefined,
  );
  protected readonly failed = failedReads(
    () => this.i18n.t().problem,
    () => [this.comparison, this.related, this.decisions, this.sources],
  );

  /** `null` until the group answers: without it a merged pair would offer Merge. */
  protected readonly tie = computed(() => {
    if (!this.comparison.hasValue() || !this.related.hasValue()) return null;
    const { vacancy, other } = this.comparison.value();
    return pairTie(vacancy.vacancy, other.vacancy, this.related.value().members);
  });

  protected readonly actions = computed<CompareActions | null>(() => {
    if (this.related.error()) return null;
    const kind = this.tie()?.kind;
    if (kind === 'merged') return 'split';
    return kind === 'linked' ? 'merge-or-keep' : 'merge';
  });

  /** `Merged by the system, 13 Nov · 95% contained · other site`, or the containment of a pair never decided. */
  protected readonly line = computed(() => {
    // Without the journal, "not decided" would be a claim.
    if (this.decisions.error()) return '';
    const last = this.decisionsEntries().at(-1);
    if (last) {
      const w = this.i18n.t().duplicates;
      const who = last.by === 'system' ? w.theSystem : w.youLower;
      const checked = [...this.decisionsEntries()]
        .reverse()
        .find((entry) => entry.signals !== null);
      return w.lastDecided(
        verdictPill(w, last.verdict).text,
        who,
        decisionDay(this.i18n.formats(), last.at),
        decisionNumbers(w, checked?.signals ?? null),
      );
    }
    if (!this.comparison.hasValue()) return '';
    return this.i18n.t().duplicates.notDecided(percent(this.comparison.value().containment));
  });

  protected merge(): void {
    void this.act('merge');
  }

  protected keep(): void {
    void this.act('keep');
  }

  protected split(): void {
    void this.act('split');
  }

  private async act(action: PairAction): Promise<void> {
    if (this.busy()) return;
    const tie = this.tie();
    const request = tie ? pairRequest(this.api, tie, action) : null;
    if (!request) return;
    this.busy.set(true);
    try {
      await request;
      this.done.set(this.i18n.t().duplicates.done[action]);
      this.related.reload();
      this.decisions.reload();
      this.pipeline.reload();
      this.changed.emit();
    } catch (error) {
      this.done.set(this.i18n.t().duplicates.notDone(problemMessage(error, this.i18n.t().problem)));
    } finally {
      this.busy.set(false);
    }
  }
}
