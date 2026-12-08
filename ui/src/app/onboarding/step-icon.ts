import { Component, computed, input } from '@angular/core';

type Shape =
  | { readonly kind: 'path'; readonly d: string; readonly tone?: boolean }
  | {
      readonly kind: 'circle';
      readonly cx: number;
      readonly cy: number;
      readonly r: number;
      readonly dot?: boolean;
    }
  | {
      readonly kind: 'rect';
      readonly x: number;
      readonly y: number;
      readonly width: number;
      readonly height: number;
      readonly rx: number;
      readonly tone?: boolean;
    };

/** The drawings of the ten pages on 48 × 48, one line each with a tone: still pictures. */
const ICONS: readonly (readonly Shape[])[] = [
  [
    { kind: 'circle', cx: 24, cy: 24, r: 17 },
    {
      kind: 'path',
      d: 'M7 24 H41 M24 7 C16 14 16 34 24 41 M24 7 C32 14 32 34 24 41 M10 15 H38 M10 33 H38',
    },
  ],
  [
    { kind: 'path', d: 'M12 42 V6' },
    { kind: 'path', d: 'M12 8 H38 L33 16 L38 24 H12', tone: true },
    { kind: 'path', d: 'M25 11 V21 M20 16 H30' },
  ],
  [
    { kind: 'rect', x: 4, y: 8, width: 28, height: 13, rx: 6.5, tone: true },
    { kind: 'rect', x: 16, y: 27, width: 28, height: 13, rx: 6.5 },
    { kind: 'path', d: 'M11 14.5 H25 M23 33.5 H37' },
  ],
  [
    { kind: 'path', d: 'M6 14 H42 L34 30 H14 Z', tone: true },
    { kind: 'path', d: 'M12 20 H36 M15 25 H33 M20 30 L22 38 M28 30 L26 38' },
  ],
  [
    { kind: 'path', d: 'M24 5 L40 11 V23 C40 33 33 40 24 43 C15 40 8 33 8 23 V11 Z', tone: true },
    { kind: 'path', d: 'M17 24 L22 29 L31 19' },
  ],
  [
    { kind: 'path', d: 'M24 6 V40 M16 42 H32' },
    { kind: 'path', d: 'M8 14 H40' },
    { kind: 'path', d: 'M8 14 L3 26 H13 Z M40 14 L35 26 H45 Z' },
    { kind: 'path', d: 'M6 21 H10 M8 19 V23 M38 21 H42' },
  ],
  [
    { kind: 'path', d: 'M16 6 V15 M32 6 V15' },
    { kind: 'path', d: 'M10 15 H38 V22 C38 30 32 34 24 34 C16 34 10 30 10 22 Z', tone: true },
    { kind: 'path', d: 'M24 34 V43' },
  ],
  [
    { kind: 'rect', x: 10, y: 12, width: 28, height: 22, rx: 5, tone: true },
    { kind: 'path', d: 'M24 12 V6 M20 6 H28' },
    { kind: 'circle', cx: 19, cy: 22, r: 2, dot: true },
    { kind: 'circle', cx: 29, cy: 22, r: 2, dot: true },
    { kind: 'path', d: 'M16 40 L20 37 L16 34 M23 41 H31' },
  ],
  [
    { kind: 'path', d: 'M11 5 H28 L37 14 V43 H11 Z', tone: true },
    { kind: 'path', d: 'M28 5 V14 H37' },
    { kind: 'circle', cx: 19, cy: 15, r: 3 },
    { kind: 'path', d: 'M16 24 H32 M16 30 H30 M16 36 H25' },
  ],
  [
    { kind: 'path', d: 'M12 43 V6' },
    { kind: 'path', d: 'M12 7 H38 V25 H12', tone: true },
    { kind: 'path', d: 'M12 13 H38 M12 19 H38 M18.5 7 V25 M25 7 V25 M31.5 7 V25' },
  ],
];

/** The drawn picture of a page of Onboarding, by its number. */
@Component({
  selector: 'app-step-icon',
  template: `
    <svg viewBox="0 0 48 48" aria-hidden="true" focusable="false">
      @for (shape of shapes(); track $index) {
        @switch (shape.kind) {
          @case ('path') {
            <path [attr.d]="shape.d" [class.tone]="shape.tone" />
          }
          @case ('circle') {
            <circle
              [attr.cx]="shape.cx"
              [attr.cy]="shape.cy"
              [attr.r]="shape.r"
              [class.dot]="shape.dot"
            />
          }
          @case ('rect') {
            <rect
              [attr.x]="shape.x"
              [attr.y]="shape.y"
              [attr.width]="shape.width"
              [attr.height]="shape.height"
              [attr.rx]="shape.rx"
              [class.tone]="shape.tone"
            />
          }
        }
      }
    </svg>
  `,
  styles: `
    :host {
      flex: none;
      display: block;
      width: 32px;
      height: 32px;
      margin-top: 1px;
      color: var(--accent);
    }
    svg {
      display: block;
      width: 100%;
      height: 100%;
      fill: none;
      stroke: currentColor;
      stroke-width: 1.5;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .tone {
      fill: var(--accent-soft);
    }
    .dot {
      fill: currentColor;
      stroke: none;
    }
    @media (max-width: 640px) {
      :host {
        width: 28px;
        height: 28px;
      }
    }
  `,
})
export class StepIcon {
  /** The page, 1 to 10. */
  readonly page = input.required<number>();
  protected readonly shapes = computed(() => ICONS[this.page() - 1] ?? []);
}
