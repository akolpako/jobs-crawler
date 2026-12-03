import { Component, input } from '@angular/core';

export type StageKey = 'collect' | 'evaluate' | 'review' | 'prepare' | 'applied';

/** Letter and colour of the source collecting now, as its adapter declares them. */
export interface SourceMark {
  readonly letter: string;
  readonly color: string;
}

/**
 * The 48 by 48 drawing of a stage (`design/app.js`). While the stage runs it moves: the spider of Collect reels
 * threads from the badge of the current source, dots fall into the funnel of Evaluate. Still under
 * `prefers-reduced-motion`.
 */
@Component({
  selector: 'app-stage-picture',
  template: `
    <svg class="pic" [class.running]="running()" viewBox="0 0 48 48" aria-hidden="true">
      @switch (key()) {
        @case ('collect') {
          <svg:g class="spider" transform="translate(0 -3.375) scale(1.5)">
            <svg:path class="thread" d="M16 2.25 V11" />
            @if (running() && source()) {
              <svg:path class="thread" d="M21.5 29 Q22.5 30.5 24 30.25" />
            }
            <svg:path
              d="M12.5 17.5 L8 16 L5 12.5 M12.5 20 L8 21 L5.5 25 M13.5 22 L11 25.5 L10.5 29"
            />
            <svg:path
              d="M19.5 17.5 L24 16 L27 12.5 M19.5 20 L24 21 L26.5 25 M18.5 22 L21 25.5 L21.5 29"
            />
            <svg:path class="reel-l" d="M13 15.5 L9.5 12 L8 7.5" />
            <svg:path class="reel-r" d="M19 15.5 L22.5 12 L24 7.5" />
            <svg:ellipse class="body" cx="16" cy="19.8" rx="3.9" ry="4.9" />
            <svg:circle class="body" cx="16" cy="13.2" r="2.6" />
          </svg:g>
          @if (running() && source(); as mark) {
            <svg:g class="src">
              <svg:rect x="36" y="36" width="12" height="12" rx="3" [attr.fill]="mark.color" />
              <svg:text x="42" y="45.2">{{ mark.letter }}</svg:text>
            </svg:g>
          }
        }
        @case ('evaluate') {
          <svg:circle class="dot fall" cx="17" cy="7" r="1.8" />
          <svg:circle class="dot fall" cx="25" cy="5" r="1.8" />
          <svg:circle class="dot fall" cx="32" cy="8" r="1.8" />
          <svg:path class="f" d="M8 15 H40 L28 29 V40 L20 43 V29 Z" />
        }
        @case ('review') {
          <svg:path
            class="f"
            d="M6 28 L12 10 H36 L42 28 V38 A2 2 0 0 1 40 40 H8 A2 2 0 0 1 6 38 Z"
          />
          <svg:path d="M6 28 H16 L18 33 H30 L32 28 H42 M17 16 H31 M15 21.5 H33" />
        }
        @case ('prepare') {
          <svg:path class="f" d="M10 5 H26 L34 13 V43 H10 Z" />
          <svg:path d="M26 5 V13 H34 M15 21 H29 M15 27 H27 M15 33 H22" />
          <svg:path class="f" d="M28 44 L30 36.5 L40.5 26 L45 30.5 L34.5 41 Z" />
        }
        @case ('applied') {
          <svg:path class="f" d="M44 6 L4 22 L19 28 L25 43 Z" />
          <svg:path d="M44 6 L19 28" />
          <svg:path d="M5 36 L11 33 M9 43 L14 39" />
        }
      }
    </svg>
  `,
  styles: `
    :host {
      display: block;
    }
    .pic {
      display: block;
      width: 100%;
      height: 100%;
      fill: none;
      stroke: currentColor;
      stroke-linecap: round;
      stroke-linejoin: round;
      overflow: hidden;
    }
    .pic * {
      vector-effect: non-scaling-stroke;
    }
    .f {
      fill: var(--tone);
    }
    .dot {
      fill: currentColor;
      stroke: none;
    }
    .src rect {
      stroke: none;
    }
    .src text {
      fill: #fff;
      stroke: none;
      font: 600 9px var(--font-ui);
      text-anchor: middle;
    }
    .spider,
    .spider * {
      vector-effect: none;
      stroke-width: 1.9;
    }
    .spider .thread {
      stroke-width: 1.4;
      stroke-linecap: butt;
    }
    .spider .body {
      fill: currentColor;
      stroke: none;
    }
    .reel-l {
      transform-origin: 13px 15.5px;
    }
    .reel-r {
      transform-origin: 19px 15.5px;
    }
    @media (prefers-reduced-motion: no-preference) {
      .running .reel-l {
        animation: reel-l 0.7s ease-in-out infinite;
      }
      .running .reel-r {
        animation: reel-r 0.7s ease-in-out -0.35s infinite;
      }
      .running .thread {
        stroke-dasharray: 2.5 3;
        animation: pull 0.45s linear infinite;
      }
      .running .fall {
        animation: fall 1.2s ease-in infinite;
      }
      .running .fall:nth-of-type(2) {
        animation-delay: 0.4s;
      }
      .running .fall:nth-of-type(3) {
        animation-delay: 0.8s;
      }
    }
    @keyframes reel-l {
      0%,
      100% {
        transform: rotate(-16deg);
      }
      50% {
        transform: rotate(12deg);
      }
    }
    @keyframes reel-r {
      0%,
      100% {
        transform: rotate(-2deg);
      }
      50% {
        transform: rotate(-26deg);
      }
    }
    @keyframes pull {
      to {
        stroke-dashoffset: 5.5;
      }
    }
    @keyframes fall {
      0% {
        transform: translateY(-4px);
        opacity: 0;
      }
      30% {
        opacity: 1;
      }
      100% {
        transform: translateY(9px);
        opacity: 0;
      }
    }
  `,
})
export class StagePicture {
  readonly key = input.required<StageKey>();
  readonly running = input(false);
  /** The source collecting now; only Collect shows it, while it runs. */
  readonly source = input<SourceMark | null>(null);
}
