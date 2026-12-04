import { Component, computed, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { StatusIcon, StatusKind } from '../../shared/status-icon/status-icon';
import { I18n } from '../../i18n/i18n';

/** Something to look at and the screen where it is handled. */
export interface AttentionItem {
  readonly status: StatusKind;
  readonly text: string;
  /** Name of the screen, such as `Collect`. */
  readonly linkLabel: string;
  readonly link: string;
  readonly queryParams?: Readonly<Record<string, string>>;
}

/** The list "Needs attention" of the Digest: a status, what happened and a link to where it is handled. */
@Component({
  selector: 'app-attention',
  imports: [StatusIcon, RouterLink],
  template: `
    @if (items().length > 0) {
      <ul class="attn">
        @for (item of rows(); track $index) {
          <li>
            <app-status-icon [kind]="item.status" [label]="item.label" />
            <span>{{ item.text }}</span>
            <a [routerLink]="item.link" [queryParams]="item.queryParams ?? null">{{
              item.linkLabel
            }}</a>
          </li>
        }
      </ul>
    } @else {
      <p class="none">{{ t().digest.nothingNeedsYou }}</p>
    }
  `,
  styles: `
    .attn {
      display: grid;
      gap: 2px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    li {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 10px;
      align-items: center;
      padding: 8px 4px;
      border-top: 1px solid var(--line);
      font-size: var(--t-body);
    }
    li:first-child {
      border-top: 0;
    }
    a {
      color: inherit;
      border-bottom: 1px solid var(--line-strong);
      font-weight: 500;
      text-decoration: none;
      white-space: nowrap;
    }
    a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .none {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
  `,
})
export class AttentionList {
  protected readonly t = inject(I18n).t;
  readonly items = input.required<readonly AttentionItem[]>();

  /** A queue that waits says so: its icon would otherwise read "Did not run". */
  protected readonly rows = computed(() =>
    this.items().map((item) => ({
      ...item,
      label: item.status === 'idle' ? this.t().digest.waiting : undefined,
    })),
  );
}
