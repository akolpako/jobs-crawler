import { Component, computed, ElementRef, inject, input, output, viewChild } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { OnboardingAnswers } from './onboarding-answers';
import { MAX_WEIGHT, MIN_WEIGHT, Point, Side, sumBad } from './points';

/**
 * A plus or a minus of page 6: the switch, the text edited in place, the sum of a salary point and the weight 1–5.
 * A switch or a weight changes the row in place; switched off, its texts turn muted without opacity.
 */
@Component({
  selector: 'app-point-row',
  template: `
    <div class="item" [class.off]="!point().on" [class.bad]="bad()">
      <label class="switch">
        <input
          type="checkbox"
          role="switch"
          [checked]="point().on"
          [attr.aria-label]="short()"
          (change)="edit({ on: checked($event) })"
        />
      </label>
      <div class="text">
        <div class="ed">
          <textarea
            #box
            class="txt"
            rows="1"
            [value]="text()"
            [attr.aria-label]="w().textOf(short())"
            (input)="edit({ text: value($event) })"
            (keydown.enter)="$event.preventDefault(); blur($event)"
          ></textarea>
          <svg class="pen" viewBox="0 0 24 24" aria-hidden="true" (click)="focusText()">
            <path d="M4 20h4L19 9l-4-4L4 16v4ZM13.5 6.5l4 4" />
          </svg>
        </div>
        @if (point().sum !== null) {
          <input
            class="field sum"
            [class.bad]="bad()"
            [attr.inputmode]="severalCurrencies() ? 'text' : 'numeric'"
            [value]="point().sum"
            [placeholder]="sumHint()"
            [attr.aria-label]="sumLabel()"
            [attr.aria-invalid]="bad() ? 'true' : null"
            [attr.aria-describedby]="severalCurrencies() ? 'sum-currencies-' + point().key : null"
            (input)="edit({ sum: value($event) })"
            (keydown.enter)="$event.preventDefault()"
          />
          @if (severalCurrencies(); as several) {
            <span class="each" [id]="'sum-currencies-' + point().key">{{
              w().inEach(several)
            }}</span>
          }
        }
      </div>
      <div class="weight">
        <span class="lbl" aria-hidden="true">{{ w().weight }}</span>
        <span class="w" role="group" [attr.aria-label]="w().weightOf(short())">
          <button
            type="button"
            [attr.aria-label]="w().less"
            [attr.aria-disabled]="point().weight <= min"
            (click)="weigh(-1)"
          >
            −
          </button>
          <output>{{ shownWeight() }}</output>
          <button
            type="button"
            [attr.aria-label]="w().more"
            [attr.aria-disabled]="point().weight >= max"
            (click)="weigh(1)"
          >
            +
          </button>
        </span>
      </div>
    </div>
  `,
  styleUrls: ['./switch.css'],
  styles: `
    :host {
      display: block;
    }
    .item {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr) auto;
      grid-template-areas: 'sw text w';
      align-items: start;
      column-gap: 12px;
      padding: 8px 0;
      border-top: 1px solid var(--line);
    }
    .item.bad {
      border-top-color: var(--red-line);
      box-shadow: 0 1px 0 var(--red-line);
    }
    .item > .switch {
      grid-area: sw;
      min-height: 32px;
    }
    .text {
      grid-area: text;
      min-width: 0;
      padding: 6px 0;
    }
    .ed {
      display: flex;
      align-items: flex-start;
      gap: 8px;
    }
    .txt {
      flex: 1;
      min-width: 0;
      margin: 0;
      padding: 0;
      border: 0;
      border-radius: var(--r-s);
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      line-height: 20px;
      resize: none;
      field-sizing: content;
      overflow: hidden;
      cursor: text;
    }
    .txt:focus {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .pen {
      flex: none;
      width: 14px;
      height: 14px;
      margin-top: 3px;
      fill: none;
      stroke: var(--faint);
      stroke-width: 2;
      stroke-linecap: round;
      stroke-linejoin: round;
      cursor: text;
    }
    .lbl {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .text > .lbl {
      display: block;
    }
    .sum {
      display: block;
      width: 176px;
      min-height: 32px;
      margin-top: 8px;
      padding: 4px 8px;
      border-color: var(--edge);
      font-size: var(--t-meta);
    }
    .sum:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .sum.bad {
      border-color: var(--red);
    }
    .each {
      display: block;
      margin-top: 4px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .item.off .txt,
    .item.off output,
    .item.off .sum {
      color: var(--muted);
    }
    .item.off .lbl {
      color: var(--faint);
    }
    .weight {
      grid-area: w;
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .weight > .lbl {
      display: none;
    }
    .w {
      display: inline-flex;
      align-items: center;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-m);
    }
    .w button {
      width: 32px;
      height: 30px;
      padding: 0;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      cursor: pointer;
    }
    .w button:hover {
      background: var(--panel-2);
      color: var(--text);
    }
    .w button:active {
      background: var(--nav-active);
    }
    .w button:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .w button[aria-disabled='true'] {
      background: none;
      color: var(--line-strong);
      cursor: not-allowed;
    }
    output {
      min-width: 24px;
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-variant-numeric: tabular-nums;
      text-align: center;
    }
    @media (max-width: 899px) {
      .item > .switch,
      .sum {
        min-height: 40px;
      }
      .w button {
        width: 40px;
        height: 40px;
      }
      .text {
        padding: 0;
      }
      /* The sum keeps its room from the weight under it. */
      .text:has(.sum) {
        padding-bottom: 6px;
      }
      .txt {
        min-height: 40px;
        padding: 10px 0;
      }
      .pen {
        margin-top: 13px;
      }
    }
    @media (max-width: 640px) {
      .item {
        grid-template-columns: auto minmax(0, 1fr);
        grid-template-areas: 'sw text' '. w';
      }
      .weight {
        padding-bottom: 4px;
      }
      .weight > .lbl {
        display: inline;
      }
      .w button {
        width: 44px;
        height: 42px;
      }
    }
  `,
})
export class PointRow {
  private readonly i18n = inject(I18n);
  private readonly answers = inject(OnboardingAnswers);
  private readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.points);

  readonly point = input.required<Point>();
  readonly side = input.required<Side>();
  readonly text = input.required<string>();
  /** The short name of the point: its switch and its fields are named by it. */
  readonly short = input.required<string>();
  /** What changed in the point; the owner applies it to the point as it stands then. */
  readonly changed = output<Partial<Point>>();

  private readonly textBox = viewChild.required<ElementRef<HTMLTextAreaElement>>('box');
  protected readonly min = MIN_WEIGHT;
  protected readonly max = MAX_WEIGHT;
  protected readonly bad = computed(() => sumBad(this.point(), this.answers.merged().currencies));
  protected readonly shownWeight = computed(
    () => `${this.side() === 'minus' ? '−' : ''}${this.point().weight}`,
  );
  protected readonly sumLabel = computed(() =>
    this.point().key === 'salaryFloor' ? this.w().floor : this.w().target,
  );
  /**
   * The currencies of the chosen countries when there are several, else `null`. They stand under the field: the
   * field is too narrow to name them in its placeholder. The sums are then typed with their codes, which a digit
   * keyboard cannot give.
   */
  protected readonly severalCurrencies = computed(() => {
    const currencies = this.answers.merged().currencies;
    return currencies.length > 1 ? currencies : null;
  });
  /** The sum, and the currency when the chosen countries have one: "target per year, CHF". */
  protected readonly sumHint = computed(() => {
    const currencies = this.answers.merged().currencies;
    return currencies.length === 1 ? `${this.sumLabel()}, ${currencies[0]}` : this.sumLabel();
  });

  protected value(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  protected checked(event: Event): boolean {
    return (event.target as HTMLInputElement).checked;
  }

  protected blur(event: Event): void {
    (event.target as HTMLElement).blur();
  }

  protected focusText(): void {
    this.textBox().nativeElement.focus();
  }

  protected edit(change: Partial<Point>): void {
    this.changed.emit(change);
  }

  protected weigh(by: number): void {
    const weight = this.point().weight + by;
    if (weight < MIN_WEIGHT || weight > MAX_WEIGHT) return;
    this.edit({ weight });
  }
}
