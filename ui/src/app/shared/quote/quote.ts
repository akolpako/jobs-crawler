import { Component, input } from '@angular/core';

/** The quote of the filter from the vacancy text. */
@Component({
  selector: 'app-quote',
  template: `
    <blockquote class="quote">
      {{ text() }}
      @if (cite(); as by) {
        <cite>{{ by }}</cite>
      }
    </blockquote>
  `,
  styles: `
    :host {
      display: block;
    }
    /* Not "host + host": Angular scopes the second one as a child of the template, so it never matches. */
    :host:not(:first-of-type) {
      margin-top: 8px;
    }
    .quote {
      margin: 0;
      padding: 10px 14px;
      border-left: 3px solid var(--minus);
      border-radius: 0 var(--r-m) var(--r-m) 0;
      background: var(--minus-soft);
      max-width: 68ch;
    }
    cite {
      display: block;
      margin-top: 4px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-style: normal;
    }
  `,
})
export class Quote {
  readonly text = input.required<string>();
  /** Who says so, such as the rule and the step; none when absent. */
  readonly cite = input<string>();
}
