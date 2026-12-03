import { Component, computed, input } from '@angular/core';
import { lineBlocks } from '../text-lines';

/**
 * The brief of the company the agent wrote, as paragraphs and lists the way a vacancy text is split; empty until one
 * exists.
 */
@Component({
  selector: 'app-company-card',
  template: `
    <div class="company-card">
      @if (blocks().length > 0) {
        @for (block of blocks(); track $index) {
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
      } @else {
        <p class="none">
          No brief yet. The agent writes one when it rates a vacancy that can reach a better group.
        </p>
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
  /** `null` until the agent wrote a brief; lines that start with `- ` are a list. */
  readonly brief = input.required<string | null>();
  /** Headcount; `null` when unknown. */
  readonly size = input<string | null>(null);
  /** Reviews in short; `null` when unknown. */
  readonly reviews = input<string | null>(null);
  /** `null` when unknown. */
  readonly interviewStyle = input<string | null>(null);

  protected readonly blocks = computed(() => lineBlocks(this.brief() ?? '', (line) => line));
  protected readonly details = computed(() =>
    [
      { label: 'Size', value: this.size() },
      { label: 'Reviews', value: this.reviews() },
      { label: 'Interviews', value: this.interviewStyle() },
    ].filter((detail): detail is { label: string; value: string } => detail.value !== null),
  );
}
