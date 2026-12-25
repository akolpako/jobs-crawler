import { Component, input } from '@angular/core';
import { ProviderKind } from '../../api/model';

/**
 * The mark of an AI provider in the colour of the text, 16px unless the parent sets `--logo`. It only accompanies the
 * name of the provider, so a screen reader passes over it. The marks are of Simple Icons: `LICENSE-simple-icons.txt`.
 */
@Component({
  selector: 'app-provider-logo',
  template: `
    <svg viewBox="0 0 24 24" aria-hidden="true">
      @switch (provider()) {
        @case ('anthropic') {
          <svg:path
            d="M17.3041 3.541h-3.6718l6.696 16.918H24Zm-10.6082 0L0 20.459h3.7442l1.3693-3.5527h7.0052l1.3693 3.5528h3.7442L10.5363 3.5409Zm-.3712 10.2232 2.2914-5.9456 2.2914 5.9456Z"
          />
        }
      }
    </svg>
  `,
  styles: `
    :host {
      display: block;
      width: var(--logo, 16px);
      height: var(--logo, 16px);
    }
    svg {
      display: block;
      width: 100%;
      height: 100%;
      fill: currentColor;
    }
  `,
})
export class ProviderLogo {
  readonly provider = input.required<ProviderKind>();
}
