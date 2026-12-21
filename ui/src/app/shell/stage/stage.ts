import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../i18n/i18n';
import { StagePicture } from '../../shared/stage-picture/stage-picture';
import { Tip } from '../../shared/tip/tip';
import { WriteControl } from '../../shared/writes';
import { StageAct, stageTip, StageView } from './stage-view';

/**
 * One stage: picture, name and marks, a link to its screen. Marks: `AI` with the number waiting for evaluation (pale
 * when nothing waits), amber `!` on a problem, violet number waiting for the user, the round button of Collect and
 * Evaluate (play, Stop while the built-in evaluation runs, grey when it cannot start).
 * `strip` is a tab with no bubble: its problem is told on the screen of the stage, its counts and problem to a screen
 * reader in the link. A count over 99 reads `99+`; under 900px only the open stage shows its name, so all five fit on
 * a phone. `large` (Digest) is a tile with the marks on its corners and its name under it, with one bubble on its link:
 * the problem or the state of its run and its numbers; the marks carry none of their own.
 */
@Component({
  selector: 'li[app-stage]',
  imports: [RouterLink, StagePicture, Tip, WriteControl],
  template: `
    @if (size() === 'strip') {
      <a [routerLink]="stage().link" [attr.aria-current]="current() ? 'page' : null">
        <app-stage-picture
          class="pic"
          [key]="stage().key"
          [running]="stage().running"
          [source]="stage().source"
        />
        <span class="word">{{ stage().name }}</span>
        @if (stage().waitingForAgent !== null) {
          <span class="cnt ai" [class.none]="!stage().waitingForAgent"
            >{{ t().shell.aiBadge }}{{ aiCount()
            }}<span class="sr-only">: {{ aiText() }}</span></span
          >
        }
        @if (stage().problem; as problem) {
          <span class="cnt warn"
            >!<span class="sr-only">: {{ problem }}</span></span
          >
        }
        @if (stage().waitingForUser > 0) {
          <span class="cnt you"
            >{{ youCount() }}<span class="sr-only"> {{ youText() }}</span></span
          >
        }
      </a>
    } @else {
      <span class="tilewrap">
        <a
          class="tile"
          [routerLink]="stage().link"
          [appTip]="tip()"
          [attr.aria-current]="current() ? 'page' : null"
          ><app-stage-picture
            class="pic"
            [key]="stage().key"
            [running]="stage().running"
            [source]="stage().source"
          /><span class="sr-only">{{ stage().name }}</span></a
        >
        @if (stage().problem; as problem) {
          <span class="bdg warn" aria-hidden="true">!</span>
        } @else if (stage().waitingForUser > 0) {
          <span class="bdg you" aria-hidden="true">{{ stage().waitingForUser }}</span>
        }
        @if (stage().waitingForAgent !== null) {
          <span class="bdg ai" [class.has]="stage().waitingForAgent" aria-hidden="true"
            >{{ t().shell.aiBadge }}
            @if (stage().waitingForAgent) {
              <b>{{ stage().waitingForAgent }}</b>
            }
          </span>
        }
      </span>
      <span class="name" aria-hidden="true">{{ stage().name }}</span>
    }
    @if (stage().run; as run) {
      @switch (run.act) {
        @case ('settings') {
          <a
            class="run off"
            routerLink="/settings/ai"
            [appTip]="run.tip"
            tipSilent
            [attr.aria-label]="run.tip"
            ><svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 1 L11 6 L2 11 Z" /></svg
          ></a>
        }
        @case ('stop') {
          <button
            class="run stop"
            type="button"
            [appTip]="run.tip"
            tipSilent
            [attr.aria-label]="run.tip"
            [appWrite]="busy()"
            (click)="act.emit('stop')"
          >
            <svg viewBox="0 0 12 12" aria-hidden="true">
              <rect x="2" y="2" width="8" height="8" rx="1" />
            </svg>
          </button>
        }
        @case ('stopping') {
          <button
            class="run stop"
            type="button"
            [appTip]="run.tip"
            tipSilent
            [attr.aria-label]="run.tip"
            disabled
          >
            <svg viewBox="0 0 12 12" aria-hidden="true">
              <rect x="2" y="2" width="8" height="8" rx="1" />
            </svg>
          </button>
        }
        @default {
          <button
            class="run"
            type="button"
            [appTip]="run.tip"
            tipSilent
            [attr.aria-label]="run.tip"
            [disabled]="run.act === 'off' || (run.act === 'collect' && stage().running)"
            [appWrite]="busy()"
            (click)="act.emit(run.act)"
          >
            <svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 1 L11 6 L2 11 Z" /></svg>
          </button>
        }
      }
    }
  `,
  host: {
    class: 'stage',
    '[class.strip]': "size() === 'strip'",
    '[class.large]': "size() === 'large'",
    '[class.running]': 'stage().running',
    '[class.warned]': 'stage().problem !== null',
    '[class.current]': 'current()',
    '[attr.data-stage]': 'stage().key',
  },
  styleUrl: './stage.css',
})
export class Stage {
  readonly stage = input.required<StageView>();
  readonly current = input(false);
  readonly size = input<'strip' | 'large'>('strip');
  /** A start or a stop of this stage is being sent. */
  readonly busy = input(false);
  /** The round button was pressed: start a collection, start the built-in evaluation or stop it. */
  readonly act = output<StageAct>();

  protected readonly t = inject(I18n).t;
  /** The bubble of the tile; none when the stage has nothing to say beyond its name. */
  protected readonly tip = computed(() => {
    const parts = stageTip(this.stage());
    return parts ? this.t().pipeline.tip(this.stage().name, parts) : null;
  });
  protected readonly aiText = computed(() => {
    const waiting = this.stage().waitingForAgent;
    const t = this.t();
    return waiting ? t.pipeline.waitForEvaluation(waiting) : t.shell.agentIdle;
  });
  protected readonly youText = computed(() =>
    this.t().shell.waitForYou(this.stage().waitingForUser),
  );
  protected readonly aiCount = computed(() => {
    const waiting = this.stage().waitingForAgent;
    return waiting ? ` ${stripCount(waiting)}` : '';
  });
  protected readonly youCount = computed(() => stripCount(this.stage().waitingForUser));
}

function stripCount(count: number): string {
  return count > 99 ? '99+' : String(count);
}
