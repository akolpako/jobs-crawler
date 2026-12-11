import { NgTemplateOutlet } from '@angular/common';
import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { LineBlock, lineBlocks } from '../text-lines';
import { More } from '../more/more';
import { Catalog } from '../../i18n/en';
import { I18n } from '../../i18n/i18n';

/** How a company interviews, as the API keys it. */
export type InterviewStyle = keyof Catalog['shared']['interviewStyles'];

/**
 * The brief of the company the agent wrote, as paragraphs and lists the way a vacancy text is split; empty until one
 * exists. `short` shows its first sentence and the known facts, the rest behind one disclosure.
 */
@Component({
  selector: 'app-company-card',
  imports: [More, NgTemplateOutlet],
  template: `
    <ng-template #text let-blocks>
      @for (block of blocks; track $index) {
        @if (block.kind === 'p') {
          <p>{{ block.line }}</p>
        } @else {
          <ul>
            @for (item of block.items; track $index) {
              <li>{{ item }}</li>
            }
          </ul>
        }
      }
    </ng-template>
    <div class="company-card">
      @if (blocks().length > 0) {
        <ng-container
          [ngTemplateOutlet]="text"
          [ngTemplateOutletContext]="{ $implicit: shown().lead }"
        />
        @if (details().length > 0) {
          <dl>
            @for (detail of details(); track detail.label) {
              <div>
                <dt>{{ detail.label }}</dt>
                <dd>{{ detail.value }}</dd>
              </div>
            }
          </dl>
        }
        @if (shown().rest.length > 0) {
          <app-more [label]="t().shared.companyCard.more">
            <ng-container
              [ngTemplateOutlet]="text"
              [ngTemplateOutletContext]="{ $implicit: shown().rest }"
            />
          </app-more>
        }
      } @else {
        <p class="none">{{ t().shared.companyCard.none }}</p>
      }
    </div>
  `,
  styles: `
    p,
    ul {
      margin: 0;
      max-width: 68ch;
      text-wrap: pretty;
    }
    p + p,
    ul + p,
    p + ul {
      margin-top: 8px;
    }
    ul {
      padding-left: 18px;
      list-style: disc;
    }
    li + li {
      margin-top: 4px;
    }
    dl {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 24px;
      margin: 10px 0 0;
      font-size: var(--t-body);
    }
    dl div {
      display: flex;
      gap: 6px;
    }
    dt {
      color: var(--faint);
    }
    dd {
      margin: 0;
    }
    .none {
      color: var(--muted);
    }
  `,
})
export class CompanyCard {
  protected readonly t = inject(I18n).t;
  /** `null` until the agent wrote a brief; lines that start with `- ` are a list. */
  readonly brief = input.required<string | null>();
  /** Headcount; `null` when unknown. */
  readonly size = input<string | null>(null);
  /** Reviews in short; `null` when unknown. */
  readonly reviews = input<string | null>(null);
  /** `null` when unknown; shown in the language of the interface. */
  readonly interviewStyle = input<InterviewStyle | null>(null);
  readonly short = input(false, { transform: booleanAttribute });

  protected readonly blocks = computed(() => lineBlocks(this.brief() ?? '', (line) => line));
  /** What shows at once and what waits behind the disclosure. */
  protected readonly shown = computed(() =>
    this.short() ? splitLead(this.blocks()) : { lead: this.blocks(), rest: [] },
  );
  protected readonly details = computed(() =>
    [
      { label: this.t().shared.companyCard.size, value: this.size() },
      { label: this.t().shared.companyCard.reviews, value: this.reviews() },
      { label: this.t().shared.companyCard.interviews, value: this.styleWord() },
    ].filter((detail): detail is { label: string; value: string } => detail.value !== null),
  );

  private styleWord(): string | null {
    const style = this.interviewStyle();
    return style === null ? null : this.t().shared.interviewStyles[style];
  }
}

/** The first sentence of a brief, and the rest of it: the rest of that paragraph, then the other blocks. */
function splitLead(blocks: readonly LineBlock<string>[]): {
  lead: LineBlock<string>[];
  rest: LineBlock<string>[];
} {
  const [first, ...others] = blocks;
  if (first?.kind !== 'p') return { lead: first ? [first] : [], rest: others };
  const [sentence, ...more] = first.line.split(/(?<=[.!?])\s+/);
  const tail: LineBlock<string>[] = more.length > 0 ? [{ kind: 'p', line: more.join(' ') }] : [];
  return { lead: [{ kind: 'p', line: sentence }], rest: [...tail, ...others] };
}
