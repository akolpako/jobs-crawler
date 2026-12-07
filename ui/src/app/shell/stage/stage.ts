import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../i18n/i18n';
import { StagePicture } from '../../shared/stage-picture/stage-picture';
import { StageAct, stageTip, StageView } from './stage-view';

/**
 * One stage: picture, name and marks, a link to its screen. Marks: `AI` with the number waiting for the agent (pale
 * when nothing waits), amber `!` on a problem, violet number waiting for the user, the round button of Collect and
 * Evaluate (play, Stop while the built-in evaluation runs, grey when it cannot start).
 * `strip` is a tab; `large` (Digest) a tile with the marks on its corners and the numbers under it. In the strip a
 * count over 99 reads `99+`, the exact one is in the tooltip; under 900px only the open stage shows its name, so all
 * five fit on a phone.
 */
@Component({
  selector: 'li[app-stage]',
  imports: [RouterLink, StagePicture],
  template: `
    @if (size() === 'strip') {
      <a
        [routerLink]="stage().link"
        [title]="tip()"
        [attr.aria-current]="current() ? 'page' : null"
      >
        <app-stage-picture
          class="pic"
          [key]="stage().key"
          [running]="stage().running"
          [source]="stage().source"
        />
        <span class="word">{{ stage().name }}</span>
        @if (stage().waitingForAgent !== null) {
          <span class="cnt ai" [class.none]="!stage().waitingForAgent" [title]="aiText()"
            >AI{{ aiCount() }}<span class="sr-only">: {{ aiText() }}</span></span
          >
        }
        @if (stage().problem; as problem) {
          <span class="cnt warn" [title]="problem"
            >!<span class="sr-only">: {{ problem }}</span></span
          >
        }
        @if (stage().waitingForUser > 0) {
          <span class="cnt you" [title]="youText()"
            >{{ youCount() }}<span class="sr-only"> {{ youText() }}</span></span
          >
        }
      </a>
    } @else {
      <span class="tilewrap">
        <a
          class="tile"
          [routerLink]="stage().link"
          [title]="tip()"
          [attr.aria-current]="current() ? 'page' : null"
          ><app-stage-picture
            class="pic"
            [key]="stage().key"
            [running]="stage().running"
            [source]="stage().source"
          /><span class="sr-only">{{ stage().name }}: {{ tip() }}</span></a
        >
        @if (stage().problem; as problem) {
          <span class="bdg warn" [title]="problem" aria-hidden="true">!</span>
        } @else if (stage().waitingForUser > 0) {
          <span class="bdg you" [title]="youText()" aria-hidden="true">{{
            stage().waitingForUser
          }}</span>
        }
        @if (stage().waitingForAgent !== null) {
          <span
            class="bdg ai"
            [class.has]="stage().waitingForAgent"
            [title]="aiText()"
            aria-hidden="true"
            >AI
            @if (stage().waitingForAgent) {
              <b>{{ stage().waitingForAgent }}</b>
            }
          </span>
        }
      </span>
      <span class="name" aria-hidden="true">{{ stage().name }}</span>
      <span class="stage-facts">
        @if (stage().problem ?? stage().state; as state) {
          @if (!stage().problem && stage().stateQuery; as query) {
            <a
              class="state link"
              [routerLink]="stage().link"
              [queryParams]="query"
              [title]="stage().stateTip ?? ''"
              >{{ state }}</a><br />
          } @else {
            <span class="state">{{ state }}</span><br />
          }
        }
        @for (fact of stage().facts; track $index) {
          @if (fact.count !== undefined) {
            <b>{{ fact.count }}</b>&ngsp;
          }
          {{ fact.text }}<br />
        }
      </span>
      @if (stage().drop; as drop) {
        <span class="drop">{{ drop }}</span>
      }
    }
    @if (stage().run; as run) {
      @switch (run.act) {
        @case ('settings') {
          <a class="run off" routerLink="/settings/ai" [title]="run.tip" [attr.aria-label]="run.tip"
            ><svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 1 L11 6 L2 11 Z" /></svg
          ></a>
        }
        @case ('stop') {
          <button
            class="run stop"
            type="button"
            [title]="run.tip"
            [attr.aria-label]="run.tip"
            [disabled]="startDisabled()"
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
            [title]="run.tip"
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
            [title]="run.tip"
            [attr.aria-label]="run.tip"
            [disabled]="
              run.act === 'off' || startDisabled() || (run.act === 'collect' && stage().running)
            "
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
  /** Greys out the play button, such as while a start request is on its way. */
  readonly startDisabled = input(false);
  /** The round button was pressed: start a collection, start the built-in evaluation or stop it. */
  readonly act = output<StageAct>();

  protected readonly t = inject(I18n).t;
  protected readonly tip = computed(() => stageTip(this.stage()));
  protected readonly aiText = computed(() => {
    const waiting = this.stage().waitingForAgent;
    const words = this.t().shell;
    return waiting ? words.waitForAgent(waiting) : words.agentIdle;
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
