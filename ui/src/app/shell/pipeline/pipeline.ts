import { Component, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Stage } from '../stage/stage';
import { StageAct, StageView } from '../stage/stage-view';

/**
 * The five stages. `strip`: a line of tabs on top of the stage screens, the navigation between them. `large`
 * (Digest): tiles of 84px with their names, 52px in one row on a phone; the numbers are in the bubble of each tile. A
 * square runs to the next stage while one works.
 */
@Component({
  selector: 'app-pipeline',
  imports: [Stage],
  template: `
    <ol [class]="size()" [attr.aria-label]="t().shell.pipeline">
      @for (stage of stages(); track stage.key; let last = $last) {
        <li
          app-stage
          [stage]="stage"
          [size]="size()"
          [current]="stage.key === current()"
          [busy]="!!stage.run && busy().includes(stage.run.act)"
          (act)="act.emit($event)"
        ></li>
        @if (!last) {
          <li class="sep" [class.moving]="stage.running" aria-hidden="true">
            <i></i><i></i><i></i>
          </li>
        }
      }
    </ol>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
    }
    ol {
      display: flex;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    /* The stages carry the same class: rules of the list name the list. */
    ol.strip {
      align-items: center;
      gap: 2px;
      min-width: 0;
    }
    ol.large {
      align-items: flex-start;
      min-width: 760px;
      padding: 12px 0 4px;
    }
    .sep {
      position: relative;
      flex: none;
    }
    .strip .sep {
      width: 16px;
      border-top: 1.5px solid var(--line-strong);
    }
    .strip .sep i {
      position: absolute;
      top: -3.5px;
      left: 0;
      width: 5px;
      height: 5px;
      border-radius: var(--r-s);
      background: var(--accent);
      opacity: 0;
    }
    .strip .sep i + i {
      display: none;
    }
    /* Phone and narrow window: the lines between stages take what is left, from 3 to 16px. */
    @media (max-width: 899px) {
      :host {
        flex: 1;
      }
      ol.strip {
        flex: 1;
        gap: 0;
      }
      .strip .sep {
        flex: 1 0 3px;
        width: auto;
        max-width: 16px;
      }
    }
    .large .sep {
      flex: 1;
      min-width: 28px;
      height: 84px;
    }
    .large .sep::before {
      content: '';
      position: absolute;
      left: 4px;
      right: 6px;
      top: 50%;
      border-top: 1.5px solid var(--line-strong);
    }
    .large .sep::after {
      content: '';
      position: absolute;
      right: 5px;
      top: 50%;
      width: 7px;
      height: 7px;
      margin-top: -3.5px;
      border-top: 1.5px solid var(--line-strong);
      border-right: 1.5px solid var(--line-strong);
      transform: rotate(45deg);
    }
    /* Phone: five small tiles in one row, the arrows take what is left. */
    @media (max-width: 899px) {
      ol.large {
        min-width: 0;
        padding: 12px 0 4px;
      }
      .large .sep {
        min-width: 0;
        height: 52px;
      }
      .large .sep::before {
        left: 2px;
        right: 3px;
      }
      .large .sep::after {
        right: 2px;
        width: 5px;
        height: 5px;
        margin-top: -2.5px;
      }
    }
    .large .sep i {
      position: absolute;
      top: 50%;
      left: 4px;
      width: 6px;
      height: 6px;
      margin-top: -2.25px;
      border-radius: var(--r-s);
      background: var(--accent);
      opacity: 0;
    }
    @media (prefers-reduced-motion: no-preference) {
      .strip .moving i {
        animation: hop 1.2s linear infinite;
      }
      .large .moving i {
        animation: travel 1.8s linear infinite;
      }
      .large .moving i:nth-child(2) {
        animation-delay: 0.6s;
      }
      .large .moving i:nth-child(3) {
        animation-delay: 1.2s;
      }
    }
    @keyframes hop {
      0% {
        left: -2px;
        opacity: 0;
      }
      20%,
      80% {
        opacity: 1;
      }
      100% {
        left: 13px;
        opacity: 0;
      }
    }
    @keyframes travel {
      0% {
        left: 4px;
        opacity: 0;
      }
      15%,
      80% {
        opacity: 1;
      }
      100% {
        left: calc(100% - 16px);
        opacity: 0;
      }
    }
  `,
})
export class Pipeline {
  protected readonly t = inject(I18n).t;
  readonly stages = input.required<readonly StageView[]>();
  /** Key of the open stage; `null` on a screen outside the pipeline. */
  readonly current = input<string | null>(null);
  readonly size = input<'strip' | 'large'>('strip');
  /** The acts that are being sent; their buttons are busy. */
  readonly busy = input<readonly StageAct[]>([]);
  /** The round button of a stage was pressed. */
  readonly act = output<StageAct>();
}
