import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { PipelineStore } from '../../pipeline/pipeline-store';
import { AttentionItem, AttentionList } from '../attention/attention';
import { ProblemStage, skippedItem, stageProblems } from '../attention-view';

/**
 * What is wrong at Collect or Evaluate, as the rows Digest shows it: one sentence and one button named after the fix,
 * above the lists of the stage. Evaluate also says here that the built-in evaluation skips vacancies. Nothing while
 * there is nothing to say. On the runs of the stage a row has no button that would only open them.
 */
@Component({
  selector: 'app-stage-problems',
  imports: [AttentionList],
  template: `
    @if (items().length > 0) {
      <app-attention
        class="problem"
        [items]="items()"
        [busy]="pipeline.busyActs()"
        (acted)="pipeline.act($event)"
      />
    }
  `,
  styles: `
    .problem {
      display: block;
      margin-top: 12px;
    }
  `,
})
export class StageProblems {
  private readonly t = inject(I18n).t;
  protected readonly pipeline = inject(PipelineStore);

  readonly stage = input.required<ProblemStage>();
  /** `false` where the screen says in its own words that vacancies were skipped. */
  readonly skipped = input(true);
  /** The screen is the runs of the stage. */
  readonly onRuns = input(false, { transform: booleanAttribute });

  protected readonly items = computed(() => {
    const pipeline = this.pipeline.value();
    const rows = stageProblems(this.t(), pipeline, this.stage());
    const problems = this.onRuns() ? rows.map(withoutLinkToRuns) : rows;
    const skipped =
      this.stage() === 'evaluate' && this.skipped() ? skippedItem(this.t(), pipeline) : null;
    return skipped ? [...problems, skipped] : problems;
  });
}

/** The router ignores a link to the address it is at, so the button would do nothing. */
function withoutLinkToRuns(item: AttentionItem): AttentionItem {
  const toRuns = item.link === '/collect/runs' || item.queryParams?.['view'] === 'runs';
  return toRuns ? { ...item, fix: undefined } : item;
}
