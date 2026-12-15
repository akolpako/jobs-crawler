import { Component, computed, inject } from '@angular/core';
import { AttentionList } from '../digest/attention/attention';
import { evaluationFailure } from '../digest/attention-view';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';

/**
 * A stopped built-in evaluation as the row Digest shows it: one sentence and one button named after the fix, above
 * every list of the stage. Nothing while the evaluation runs or rests well.
 */
@Component({
  selector: 'app-evaluation-problem',
  imports: [AttentionList],
  template: `
    @if (problem(); as item) {
      <app-attention
        class="problem"
        [items]="[item]"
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
export class EvaluationProblem {
  private readonly t = inject(I18n).t;
  protected readonly pipeline = inject(PipelineStore);
  protected readonly problem = computed(() => evaluationFailure(this.t(), this.pipeline.value()));
}
