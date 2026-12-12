import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  input,
  signal,
} from '@angular/core';
import { Schemas } from '../../api/schemas';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../../shared/tip/tip';
import { FunnelStepText, layoutFunnel } from './funnel-layout';

/** The narrowest the funnel is drawn; a narrower box scrolls it. */
const MIN_WIDTH = 280;

/**
 * Every vacancy ever found, how far it went and where the rest are now: five steps with the branches that leave each,
 * waiting ones in the accent colour. A branch shows its number and one or two words; the whole phrase, and the exact
 * number of a count written short, are in its bubble.
 */
@Component({
  selector: 'app-funnel',
  imports: [Tip],
  template: `
    @if (drawing(); as d) {
      <svg
        class="chart"
        [attr.width]="d.width"
        [attr.height]="d.height"
        [attr.viewBox]="'0 0 ' + d.width + ' ' + d.height"
        role="group"
        [attr.aria-label]="label()"
      >
        @for (step of d.steps; track step.name) {
          @if (step.flow) {
            <path class="flow" [attr.d]="step.flow" />
          }
        }
        @for (branch of d.branches; track $index) {
          <g
            role="img"
            [attr.aria-label]="branch.phrase"
            [appTip]="branch.phrase"
            tipSilent
            tipReach
          >
            <path class="exit" [class.wait]="branch.waiting" [attr.d]="branch.band" />
            <rect
              class="end"
              [class.wait]="branch.waiting"
              [attr.x]="branch.end.x"
              [attr.y]="branch.end.y"
              [attr.width]="branch.end.width"
              [attr.height]="branch.end.height"
              rx="1.5"
            />
            <text
              class="exit-n"
              [class.wait]="branch.waiting"
              [attr.x]="branch.labelX"
              [attr.y]="branch.numberY"
            >
              {{ branch.short }}
            </text>
            <text class="word" [attr.x]="branch.labelX" [attr.y]="branch.wordY">
              {{ branch.word }}
            </text>
          </g>
        }
        @for (step of d.steps; track step.name) {
          <g
            role="img"
            [attr.aria-label]="step.said"
            [appTip]="step.tip"
            tipSilent
            [tipReach]="step.tip !== null"
          >
            <text class="name" [attr.x]="step.x" y="11">{{ step.name }}</text>
            <text class="n" [attr.x]="step.x" y="30">{{ step.short }}</text>
          </g>
          <rect
            class="node"
            [attr.x]="step.node.x"
            [attr.y]="step.node.y"
            [attr.width]="step.node.width"
            [attr.height]="step.node.height"
            rx="1.5"
          />
        }
      </svg>
      <p class="legend">
        <span class="key wait" aria-hidden="true"></span>{{ t().digest.chart.waiting }}
        <span class="key out" aria-hidden="true"></span>{{ t().digest.chart.out }}
        <i>{{ t().digest.chart.notToScale }}</i>
      </p>
    } @else if (nothingFound()) {
      <p class="none">{{ t().digest.chart.nothingFound }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
      overflow-x: auto;
    }
    .chart {
      display: block;
      margin-top: 2px;
      font-family: var(--font-ui);
    }
    g:focus {
      outline: none;
    }
    g:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .name,
    .word {
      fill: var(--muted);
      font-size: var(--t-meta);
    }
    .n {
      fill: var(--text);
      font-family: var(--font-num);
      font-size: var(--t-body);
      font-weight: 500;
    }
    .exit-n {
      fill: var(--muted);
      font-family: var(--font-num);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .exit-n.wait {
      fill: var(--text);
    }
    .node {
      fill: var(--muted);
    }
    .flow {
      fill: var(--muted);
      opacity: 0.18;
    }
    .exit {
      fill: var(--muted);
      opacity: 0.12;
    }
    .end {
      fill: var(--muted);
      opacity: 0.55;
    }
    .end.wait {
      fill: var(--accent);
      opacity: 1;
    }
    .none {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .legend {
      display: flex;
      align-items: center;
      gap: 6px;
      margin: 8px 0 0;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .key {
      width: 8px;
      height: 8px;
      border-radius: 2px;
    }
    .key.wait {
      background: var(--accent);
    }
    .key.out {
      margin-left: 10px;
      background: var(--muted);
      opacity: 0.55;
    }
    i {
      margin-left: auto;
      font-style: normal;
    }
  `,
})
export class Funnel {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly steps = input.required<readonly Schemas['FunnelStepBody'][]>();

  private readonly width = signal(MIN_WIDTH);

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    const measure = () => this.width.set(Math.max(Math.floor(host.clientWidth), MIN_WIDTH));
    // Measured right after the first render, in the same pass, so the chart never moves once the page shows it.
    afterNextRender({ read: measure });
    if (typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(measure);
    observer.observe(host);
    inject(DestroyRef).onDestroy(() => observer.disconnect());
  }

  private readonly texts = computed<FunnelStepText[]>(() => {
    const w = this.t().digest.chart;
    return this.steps().map((step) => ({
      name: w.steps[step.key] ?? step.key,
      count: step.count,
      said: w.step(w.steps[step.key] ?? step.key, step.count),
      exact: w.exact(w.steps[step.key] ?? step.key, step.count),
      branches: step.branches
        .filter((branch) => branch.count > 0)
        .map((branch) => ({
          count: branch.count,
          word: w.words[branch.key] ?? branch.key,
          phrase: w.phrases[branch.key]?.(branch.count) ?? `${branch.count} ${branch.key}`,
          waiting: branch.waiting,
        })),
    }));
  });

  /** Nothing was ever found: a funnel of zeros says nothing a sentence does not. */
  protected readonly nothingFound = computed(() => this.steps()[0]?.count === 0);

  protected readonly drawing = computed(() => {
    const f = this.i18n.formats();
    const thousands = this.t().digest.chart.thousands;
    return this.texts().length > 0 && !this.nothingFound()
      ? layoutFunnel(this.texts(), this.width(), (n) => f.short(n, thousands))
      : null;
  });

  protected readonly label = computed(() => {
    const w = this.t().digest.chart;
    return w.label(
      this.texts()
        .map((step) => step.said)
        .join(', '),
    );
  });
}
