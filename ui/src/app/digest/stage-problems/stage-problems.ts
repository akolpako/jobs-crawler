import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { PipelineStore } from '../../pipeline/pipeline-store';
import { AttentionList } from '../attention/attention';
import { ProblemStage, skippedItem, stageProblems } from '../attention-view';

/**
 * What is wrong at Collect or Evaluate, as the rows Digest shows it: one sentence and one button named after the fix,
 * above the lists of the stage. Evaluate also says here that the built-in evaluation skips vacancies. Nothing while
 * there is nothing to say.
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

  protected readonly items = computed(() => {
    const pipeline = this.pipeline.value();
    const problems = stageProblems(this.t(), pipeline, this.stage());
    const skipped =
      this.stage() === 'evaluate' && this.skipped() ? skippedItem(this.t(), pipeline) : null;
    return skipped ? [...problems, skipped] : problems;
  });
}
