import { NgTemplateOutlet } from '@angular/common';
import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { More } from '../more/more';
import { Catalog } from '../../i18n/en';
import { I18n } from '../../i18n/i18n';
import { BriefSource, BriefSources } from './brief-sources';
import { briefBlocks, splitLead } from './brief-text';
import { SearchSuggestions } from './search-suggestions';

/** How a company interviews, as the API keys it. */
export type InterviewStyle = keyof Catalog['shared']['interviewStyles'];

/**
 * The brief of the company the agent wrote, as paragraphs and lists the way a vacancy text is split; empty until one
 * exists. Markdown signs are not shown. `short` shows its first sentence and the known facts, the rest behind one
 * disclosure. The sources stand under the whole text: behind that disclosure where there is one. The search suggestions
 * of the brief are never behind it.
 */
@Component({
  selector: 'app-company-card',
  imports: [BriefSources, More, NgTemplateOutlet, SearchSuggestions],
  template: `
    <ng-template #text let-blocks>
      @for (block of blocks; track $index) {
        @if (block.kind === 'p') {
          <p>{{ block.line.text }}</p>
        } @else {
          <ul>
            @for (item of block.items; track $index) {
              <li>{{ item.text }}</li>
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
            <app-brief-sources [sources]="sources()" />
          </app-more>
        } @else {
          <app-brief-sources [sources]="sources()" />
        }
        <app-search-suggestions [suggestions]="suggestions()" />
      } @else {
        <p class="none">{{ missing() ?? t().shared.companyCard.none }}</p>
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
  /** `null` until the agent wrote a brief; lines that start with `- `, `* ` or `+ ` are a list. */
  readonly brief = input.required<string | null>();
  /** The web pages the brief was written from; empty when none are kept. */
  readonly sources = input<readonly BriefSource[]>([]);
  /** The HTML of the search suggestions of the brief; empty when its provider gives none. */
  readonly suggestions = input<readonly string[]>([]);
  /** Why there is no brief, where something stopped it; `null` shows that one is written later. */
  readonly missing = input<string | null>(null);
  /** Headcount; `null` when unknown. */
  readonly size = input<string | null>(null);
  /** Reviews in short; `null` when unknown. */
  readonly reviews = input<string | null>(null);
  /** `null` when unknown; shown in the language of the interface. */
  readonly interviewStyle = input<InterviewStyle | null>(null);
  readonly short = input(false, { transform: booleanAttribute });

  protected readonly blocks = computed(() => briefBlocks(this.brief() ?? ''));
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
