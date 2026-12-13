import { booleanAttribute, Component, computed, inject, input, model } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/** The foot of a table: which rows of how many, previous and next for a zero-based page. */
@Component({
  selector: 'app-pager',
  template: `
    @if (total() > 0) {
      <nav class="dt-foot" [attr.aria-label]="label() ?? t().shared.pager.label">
        <span
          >{{ t().shared.pager.range(first(), last(), total())
          }}{{ order() ? ', ' + order() : '' }}</span
        >
        @if (!onePageQuiet() || total() > size()) {
          <span class="buttons">
            <button
              type="button"
              class="btn"
              [disabled]="page() === 0"
              (click)="page.set(page() - 1)"
            >
              {{ t().shared.actions.previous }}
            </button>
            <button
              type="button"
              class="btn"
              [disabled]="last() >= total()"
              (click)="page.set(page() + 1)"
            >
              {{ t().shared.actions.next }}
            </button>
          </span>
        }
      </nav>
    }
  `,
  styles: `
    .dt-foot {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
      margin-top: 10px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-variant-numeric: tabular-nums;
    }
    .buttons {
      display: flex;
      gap: 6px;
    }
  `,
})
export class Pager {
  protected readonly t = inject(I18n).t;
  readonly page = model.required<number>();
  readonly size = input.required<number>();
  readonly total = input.required<number>();
  /** The name of the navigation; `Pages` in the language of the interface when absent. */
  readonly label = input<string>();
  /** Such as `newest first`; none when empty. */
  readonly order = input('');
  /** Leaves out Previous and Next while every row fits on one page. */
  readonly onePageQuiet = input(false, { transform: booleanAttribute });

  protected readonly first = computed(() => this.page() * this.size() + 1);
  protected readonly last = computed(() => Math.min((this.page() + 1) * this.size(), this.total()));
}
