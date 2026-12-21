import { Component, input } from '@angular/core';
import { WrongPlace } from '../api/model-calls';

/** The places of one call whose answer was not taken, a line each: the key of the spelling and why. */
@Component({
  selector: 'app-wrong-places',
  template: `
    <ul>
      @for (place of places(); track $index) {
        <li>
          <span class="key">{{ place.key }}</span>: {{ place.problem }}
        </li>
      }
    </ul>
  `,
  styles: `
    :host {
      display: block;
    }
    ul {
      margin: 0;
      padding: 0;
      list-style: none;
      color: var(--muted);
      overflow-wrap: anywhere;
    }
    li + li {
      margin-top: 4px;
    }
    .key {
      color: var(--ink);
      font-family: var(--font-num);
    }
  `,
})
export class WrongPlaces {
  readonly places = input.required<readonly WrongPlace[]>();
}
