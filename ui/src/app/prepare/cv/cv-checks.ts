import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { More } from '../../shared/more/more';
import { CvLine } from './cv-line';
import { firstSentence } from './cv-text';
import { FindingLine } from './cv-view';

/** A check as one line: its icon, its bold head and the first sentence of the rest; the other sentences are in the bubble of the icon. */
interface ShownLine {
  readonly kind: FindingLine['kind'];
  readonly label: string;
  readonly head: string;
  readonly rest: string;
}

/**
 * Checks of a CV without a model: each one that has something to say is a line, those that passed collapse into one
 * "N checks passed" that opens.
 */
@Component({
  selector: 'app-cv-checks',
  imports: [CvLine, More],
  template: `
    @if (open().length > 0) {
      <ul class="lines">
        @for (line of open(); track $index) {
          <li>
            <app-cv-line [kind]="line.kind" [label]="line.label"
              ><b>{{ line.head }}</b> {{ line.rest }}</app-cv-line
            >
          </li>
        }
      </ul>
    }
    @if (passed().length > 0) {
      <app-more [label]="t().cv.checksPassed(passed().length)">
        <ul class="lines">
          @for (line of passed(); track $index) {
            <li>
              <app-cv-line [kind]="line.kind" [label]="line.label"
                ><b>{{ line.head }}</b> {{ line.rest }}</app-cv-line
              >
            </li>
          }
        </ul>
      </app-more>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .lines {
      display: grid;
      gap: 8px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
  `,
})
export class CvChecks {
  protected readonly t = inject(I18n).t;
  readonly lines = input.required<readonly FindingLine[]>();
  /** Keys of the lines that only inform, such as the language: they count as passed. */
  readonly quiet = input<ReadonlySet<string>>(new Set());

  private readonly split = computed(() => {
    const open: ShownLine[] = [];
    const passed: ShownLine[] = [];
    for (const line of this.lines()) {
      if (line.kind === 'ok' || (line.kind === 'info' && this.quiet().has(line.key))) {
        passed.push(line);
        continue;
      }
      const [rest, more] = firstSentence(line.rest);
      open.push({ ...line, rest, label: more ? `${line.label}: ${more}` : line.label });
    }
    return { open, passed };
  });
  protected readonly open = computed(() => this.split().open);
  protected readonly passed = computed(() => this.split().passed);
}
