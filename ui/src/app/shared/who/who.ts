import { Component, inject, input } from '@angular/core';
import { CompanyAvatar } from '../company-avatar/company-avatar';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

/** A vacancy in a table cell: avatar, the role in up to two lines (whole in its bubble while it is cut), company and city. */
@Component({
  selector: 'app-who',
  imports: [Tip, CompanyAvatar],
  template: `
    <app-company-avatar [name]="company()" [size]="28" [logo]="logo()" />
    <span class="text">
      @if (href(); as link) {
        <a
          class="role"
          [href]="link"
          [appTip]="role()"
          tipCut=""
          target="_blank"
          rel="noopener noreferrer"
          >{{ role() }}</a
        >
      } @else {
        <b class="role" [appTip]="role()" tipCut="">{{ role() }}</b>
      }
      <span class="where"
        >{{ company() ?? t().shared.hiddenEmployer }}{{ city() ? ', ' + city() : '' }}</span
      >
    </span>
  `,
  styles: `
    :host {
      display: grid;
      grid-template-columns: 28px minmax(0, 1fr);
      column-gap: 10px;
      align-items: center;
      min-width: 200px;
    }
    .text {
      min-width: 0;
    }
    .role {
      display: -webkit-box;
      overflow: hidden;
      font-weight: 500;
      -webkit-box-orient: vertical;
      -webkit-line-clamp: 2;
      line-clamp: 2;
      text-decoration: none;
      color: inherit;
    }
    a.role:hover {
      color: var(--accent-strong);
    }
    .where {
      display: block;
      overflow: hidden;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
      text-overflow: ellipsis;
    }
  `,
})
export class Who {
  protected readonly t = inject(I18n).t;
  readonly role = input.required<string>();
  /** `null` for a hidden employer. */
  readonly company = input.required<string | null>();
  readonly city = input<string | null>(null);
  /** The company's logo; `null` for the initials. */
  readonly logo = input<string | null>(null);
  /** The posting; the role is plain text without it. */
  readonly href = input<string | null>(null);
}
