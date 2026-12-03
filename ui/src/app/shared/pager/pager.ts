import { Component, computed, input, model } from '@angular/core';

/** The foot of a table: which rows of how many, previous and next for a zero-based page. */
@Component({
  selector: 'app-pager',
  template: `
    @if (total() > 0) {
      <nav class="dt-foot" [attr.aria-label]="label()">
        <span>{{ first() }}–{{ last() }} of {{ total() }}{{ order() ? ', ' + order() : '' }}</span>
        <span class="buttons">
          <button
            type="button"
            class="btn"
            [disabled]="page() === 0"
            (click)="page.set(page() - 1)"
          >
            Previous
          </button>
          <button
            type="button"
            class="btn"
            [disabled]="last() >= total()"
            (click)="page.set(page() + 1)"
          >
            Next
          </button>
        </span>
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
  readonly page = model.required<number>();
  readonly size = input.required<number>();
  readonly total = input.required<number>();
  readonly label = input('Pages');
  /** Such as `newest first`; none when empty. */
  readonly order = input('');

  protected readonly first = computed(() => this.page() * this.size() + 1);
  protected readonly last = computed(() => Math.min((this.page() + 1) * this.size(), this.total()));
}
