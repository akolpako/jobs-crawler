import { Component, computed, effect, input, output } from '@angular/core';

/** `idle` hangs still and blinks and sways on hover; `leave-up` climbs its thread out; `peek` comes up and goes back. */
export type SpiderPose = 'idle' | 'leave-up' | 'peek';

/** How long a pose that ends takes: with motion, and without it (the spider fades or is not drawn). */
export const SPIDER_MS: Readonly<
  Record<Exclude<SpiderPose, 'idle'>, { motion: number; still: number }>
> = {
  'leave-up': { motion: 700, still: 400 },
  peek: { motion: 2400, still: 0 },
};

const LEGS = [
  'M26 26 Q15 15 9 22',
  'M25 31 Q13 26 7 33',
  'M25 37 Q13 38 9 47',
  'M27 42 Q20 49 18 57',
];

/** The left legs mirrored about the middle of the 64 units of the drawing. */
function mirrored(path: string): string {
  return path.replace(
    /(\d+(?:\.\d+)?) (\d+(?:\.\d+)?)/g,
    (_, x: string, y: string) => `${64 - Number(x)} ${y}`,
  );
}

/**
 * The cartoon spider of the app mark: a round body, a head with two eyes, eight legs as arcs, a thread. Decoration
 * only, hidden from screen readers and never focused. Motion only inside an element with `data-motion="on"`, which
 * the page sets when the system does not ask for less. A pose that ends says so with `done`.
 */
@Component({
  selector: 'app-spider',
  template: `
    <svg
      class="spider-art"
      [attr.data-pose]="pose()"
      [attr.viewBox]="viewBox()"
      aria-hidden="true"
      focusable="false"
    >
      <g class="sp-all">
        <line class="sp-thread" x1="32" [attr.y1]="-thread()" x2="32" y2="17" />
        <line class="sp-thread-down" x1="32" y1="52" x2="32" y2="72" />
        <g class="sp-swing">
          @for (leg of legs; track leg.id) {
            <path [attr.class]="'sp-leg sp-' + leg.id" [attr.d]="leg.d" />
          }
          <ellipse class="sp-body" cx="32" cy="40" rx="10" ry="11" />
          <circle class="sp-body" cx="32" cy="24" r="8.5" />
          <g class="sp-eyes">
            <circle class="sp-eye" cx="28.6" cy="23.5" r="2.8" />
            <circle class="sp-eye" cx="35.4" cy="23.5" r="2.8" />
            <circle class="sp-pupil" cx="29" cy="24.2" r="1.3" />
            <circle class="sp-pupil" cx="35" cy="24.2" r="1.3" />
          </g>
        </g>
      </g>
    </svg>
  `,
  styles: `
    :host {
      display: block;
    }
    .spider-art {
      display: block;
      width: 100%;
      overflow: visible;
      fill: none;
      stroke: var(--text);
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .sp-thread,
    .sp-thread-down {
      stroke-width: 1.2;
      stroke: var(--faint);
    }
    .sp-thread-down {
      display: none;
    }
    [data-pose='peek'] .sp-thread {
      display: none;
    }
    [data-pose='peek'] .sp-thread-down {
      display: inline;
    }
    .sp-leg {
      stroke-width: 2.6;
    }
    .sp-body {
      fill: var(--text);
      stroke: none;
    }
    .sp-eye {
      fill: var(--panel);
      stroke: none;
    }
    .sp-pupil {
      fill: var(--text);
      stroke: none;
    }
    .sp-eyes {
      transform-origin: 32px 23.5px;
    }
    .sp-swing {
      transform-origin: 32px 0;
    }
    .sp-l1 {
      transform-origin: 26px 26px;
    }
    .sp-l2 {
      transform-origin: 25px 31px;
    }
    .sp-l3 {
      transform-origin: 25px 37px;
    }
    .sp-l4 {
      transform-origin: 27px 42px;
    }
    .sp-r1 {
      transform-origin: 38px 26px;
    }
    .sp-r2 {
      transform-origin: 39px 31px;
    }
    .sp-r3 {
      transform-origin: 39px 37px;
    }
    .sp-r4 {
      transform-origin: 37px 42px;
    }
    .sp-l1,
    .sp-r2,
    .sp-l3,
    .sp-r4 {
      animation-delay: -0.09s !important;
    }
    :host-context([data-motion='on']) [data-pose='idle']:hover .sp-eyes {
      animation: sp-blink 0.32s ease-in-out 2;
    }
    :host-context([data-motion='on']) [data-pose='idle']:hover .sp-swing {
      animation: sp-sway 1.4s var(--ease);
    }
    :host-context([data-motion='on']) [data-pose='leave-up'] .sp-all {
      animation: sp-leave 0.7s cubic-bezier(0.55, 0, 0.75, 0.2) forwards;
    }
    :host-context([data-motion='on']) [data-pose='leave-up'] .sp-leg {
      animation: sp-step 0.18s ease-in-out infinite alternate;
    }
    :host-context([data-motion='on']) [data-pose='peek'] .sp-all {
      animation: sp-peek 2.4s var(--ease) forwards;
    }
    :host-context([data-motion='on']) [data-pose='peek'] .sp-eyes {
      animation: sp-blink 0.3s ease-in-out 0.8s 1;
    }
    :host-context([data-motion='on']) [data-pose='peek'] .sp-r1 {
      animation: sp-wave 0.36s ease-in-out 1.05s 3 alternate;
    }
    :host-context(:not([data-motion='on'])) [data-pose='leave-up'] {
      opacity: 0;
      transition: opacity 0.4s;
    }
    :host-context(:not([data-motion='on'])) [data-pose='peek'] {
      display: none;
    }
    @keyframes sp-blink {
      0%,
      100% {
        transform: scaleY(1);
      }
      50% {
        transform: scaleY(0.1);
      }
    }
    @keyframes sp-sway {
      0% {
        transform: rotate(0);
      }
      25% {
        transform: rotate(3deg);
      }
      60% {
        transform: rotate(-2deg);
      }
      100% {
        transform: rotate(0);
      }
    }
    @keyframes sp-step {
      from {
        transform: rotate(-7deg);
      }
      to {
        transform: rotate(7deg);
      }
    }
    @keyframes sp-leave {
      0% {
        transform: translateY(0);
      }
      15% {
        transform: translateY(6px);
      }
      100% {
        transform: translateY(-260px);
      }
    }
    @keyframes sp-peek {
      0% {
        transform: translateY(110px);
      }
      25%,
      75% {
        transform: translateY(0);
      }
      100% {
        transform: translateY(110px);
      }
    }
    @keyframes sp-wave {
      from {
        transform: rotate(0);
      }
      to {
        transform: rotate(-38deg);
      }
    }
  `,
})
export class Spider {
  readonly pose = input<SpiderPose>('idle');
  /** How far the thread reaches above the head, in units of the drawing (the body is 64 wide). */
  readonly thread = input(48);
  /** Motion is allowed; without it a pose that ends is done sooner. */
  readonly motion = input(true);
  /** A pose that ends (`leave-up`, `peek`) has ended. */
  readonly done = output<SpiderPose>();

  protected readonly legs = (['l', 'r'] as const).flatMap((side) =>
    LEGS.map((d, i) => ({ id: `${side}${i + 1}`, d: side === 'l' ? d : mirrored(d) })),
  );
  protected readonly viewBox = computed(() => `0 -${this.thread()} 64 ${this.thread() + 72}`);

  constructor() {
    effect((onCleanup) => {
      const pose = this.pose();
      if (pose === 'idle') return;
      const ms = this.motion() ? SPIDER_MS[pose].motion : SPIDER_MS[pose].still;
      const timer = setTimeout(() => this.done.emit(pose), ms);
      onCleanup(() => clearTimeout(timer));
    });
  }
}
