import { Component, computed, inject, input } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';
import { I18n } from '../../i18n/i18n';

/** Around the HTML: links open in a new tab, and the frame follows the light or dark theme of the app. */
const HEAD =
  '<!doctype html><meta name="color-scheme" content="light dark"><base target="_blank">' +
  '<style>body{margin:0}</style>';

/**
 * The search suggestions of the search behind a brief, HTML of the search provider shown as received. It is
 * untrusted: each one stands in a frame whose sandbox allows no scripts and gives it an origin of its own, so it
 * reaches neither the page nor its data; all it may do is open a link in a new tab. Such a frame cannot be measured,
 * so its height is fixed and what is larger scrolls inside it.
 */
@Component({
  selector: 'app-search-suggestions',
  template: `
    @for (frame of frames(); track $index) {
      <!-- sandbox stays a plain attribute before srcdoc: it holds from the first byte of the document -->
      <iframe
        sandbox="allow-popups allow-popups-to-escape-sandbox"
        [srcdoc]="frame.html"
        [title]="frame.title"
      ></iframe>
    }
  `,
  styles: `
    :host {
      display: block;
      max-width: 68ch;
    }
    iframe {
      display: block;
      width: 100%;
      height: 64px;
      margin-top: 8px;
      border: 0;
    }
  `,
})
export class SearchSuggestions {
  private readonly t = inject(I18n).t;
  private readonly sanitizer = inject(DomSanitizer);
  /** The HTML of each search, as the API gives it; empty when the brief has none. */
  readonly suggestions = input<readonly string[]>([]);

  protected readonly frames = computed(() => {
    const words = this.t().shared.companyCard.suggestions;
    const all = this.suggestions();
    return all.map((html, index) => ({
      // Trusted for `srcdoc` only, which the sandbox of the frame contains; Angular would strip the styles.
      html: this.sanitizer.bypassSecurityTrustHtml(HEAD + html),
      title: all.length > 1 ? `${words} ${index + 1}` : words,
    }));
  });
}
