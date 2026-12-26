import { Component, computed, inject, input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { CompanyBrief } from '../../api/company';
import { I18n } from '../../i18n/i18n';
import { More } from '../more/more';

export type BriefSource = CompanyBrief['sources'][number];

/** Up to this many links all show; a longer list shows one fewer and keeps the rest closed. */
const SHOWN = 4;

/**
 * The web pages the search of a brief used, as links: the title of the page, or the name of its site. The titles come
 * from foreign pages, so they are text only and take two lines at most. Nothing shows without sources.
 */
@Component({
  selector: 'app-brief-sources',
  imports: [More, NgTemplateOutlet],
  template: `
    <ng-template #list let-links>
      <ul [attr.aria-label]="words().sources">
        @for (link of links; track $index) {
          <li>
            <a [href]="link.url" target="_blank" rel="noopener noreferrer">
              <span>{{ link.name }}</span>
            </a>
          </li>
        }
      </ul>
    </ng-template>
    @if (links().length > 0) {
      <p>{{ words().sources }}</p>
      <ng-container [ngTemplateOutlet]="list" [ngTemplateOutletContext]="{ $implicit: first() }" />
      @if (rest().length > 0) {
        <app-more [label]="words().moreSources(rest().length)">
          <ng-container
            [ngTemplateOutlet]="list"
            [ngTemplateOutletContext]="{ $implicit: rest() }"
          />
        </app-more>
      }
    }
  `,
  styles: `
    :host {
      display: block;
      max-width: 68ch;
      font-size: var(--t-meta);
    }
    p {
      margin: 10px 0 2px;
      color: var(--faint);
    }
    ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    a {
      display: flex;
      align-items: center;
      min-height: 24px;
      color: var(--muted);
      text-decoration: none;
    }
    a:hover {
      color: var(--accent-strong);
    }
    span {
      display: -webkit-box;
      overflow: hidden;
      overflow-wrap: anywhere;
      -webkit-box-orient: vertical;
      -webkit-line-clamp: 2;
      text-decoration: underline var(--line-strong);
      text-underline-offset: 3px;
    }
    a:hover span {
      text-decoration-color: var(--accent);
    }
    app-more {
      margin-top: 2px;
    }
    @media (max-width: 899px) {
      a {
        min-height: 40px;
      }
    }
  `,
})
export class BriefSources {
  private readonly t = inject(I18n).t;
  readonly sources = input.required<readonly BriefSource[]>();

  protected readonly words = computed(() => this.t().shared.companyCard);
  protected readonly links = computed(() =>
    this.sources().map(({ title, url }) => ({ url, name: title?.trim() || site(url) })),
  );
  private readonly shown = computed(() =>
    this.links().length > SHOWN ? SHOWN - 1 : this.links().length,
  );
  protected readonly first = computed(() => this.links().slice(0, this.shown()));
  protected readonly rest = computed(() => this.links().slice(this.shown()));
}

/** The host of a page without `www.`; the whole text when it is no URL. */
function site(url: string): string {
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return url;
  }
}
