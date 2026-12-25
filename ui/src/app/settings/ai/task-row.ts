import { Component, computed, inject, input, output, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Effort, ModelOptions, ProviderKind, TaskOption } from '../../api/model';
import { I18n } from '../../i18n/i18n';
import { TaskPicture } from '../../shared/task-picture/task-picture';
import { Tip } from '../../shared/tip/tip';
import { ModelPicker, Picked } from './model-picker';
import { Choice, sameChoice } from './plan-draft';
import { chosenModel, fixedChoice, money, taskCost } from './task-models';

/** One AI task: its picture and name, what it costs, its model and effort. A stage left to `/jobs` shows no model. */
@Component({
  selector: 'app-task-row',
  imports: [ModelPicker, RouterLink, TaskPicture, Tip],
  template: `
    <app-task-picture [task]="task().task" [class.quiet]="quiet()" />
    <span class="nm" [class.quiet]="quiet()">
      <span [appTip]="tip()" tipReach>{{ name() }}</span>
      @if (sources() && choice().kind !== 'off') {
        <a routerLink="/settings/sources">{{ sources() }}</a>
      }
      @if (!agent() && chosen()?.gone) {
        <small class="bad">{{ w().gone(chosen()!.providerName) }}</small>
      }
    </span>
    @if (agent()) {
      @if (task().task === 'rejection_check') {
        <span class="none">{{ w().notWithSkill }}</span>
      }
    } @else {
      <span class="est">
        @if (cost() === 'unknown') {
          <span [appTip]="w().noPriceTip" tipReach>{{ w().noPrice }}</span>
        } @else if (price()) {
          <span [appTip]="priceTip()" [attr.tabindex]="priceTip() ? 0 : null">{{ price() }}</span>
        }
      </span>
      <app-model-picker
        class="pw"
        [class.full]="efforts().length === 0"
        [task]="task()"
        [options]="options()"
        [chosen]="chosen()"
        [off]="choice().kind === 'off'"
        [changed]="changed()"
        [describedBy]="refusal() ? 'refusal-' + task().task : null"
        (picked)="pick($event)"
      />
      @if (efforts().length > 0) {
        <select
          class="field eff"
          [class.changed]="effortChanged()"
          [attr.aria-label]="w().effort + ': ' + name()"
          (change)="pickEffort($event)"
        >
          @for (effort of efforts(); track effort) {
            <option [value]="effort" [selected]="effort === chosen()?.effort">{{ effort }}</option>
          }
        </select>
      }
      @if (refusal(); as text) {
        <p class="notice-error" [id]="'refusal-' + task().task">{{ text }}</p>
      }
    }
  `,
  styleUrl: './task-row.css',
})
export class TaskRow {
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.aiPlan);

  readonly task = input.required<TaskOption>();
  readonly options = input.required<ModelOptions>();
  readonly choice = input.required<Choice>();
  /** The stored choice, which marks a changed one. */
  readonly stored = input.required<Choice>();
  /** The stage is left to `/jobs`. */
  readonly agent = input(false);
  /** The link to where the task is switched on source by source; none for other tasks. */
  readonly sources = input<string | null>(null);
  /** Why the server did not take the choice. */
  readonly refusal = input<string | null>(null);

  readonly picked = output<Choice>();
  /** The user chose a provider that has no working key. */
  readonly setUp = output<ProviderKind>();

  private readonly picker = viewChild(ModelPicker);

  protected readonly name = computed(() => this.w().tasks[this.task().task]);
  protected readonly chosen = computed(() =>
    chosenModel(this.options(), this.task().task, this.choice()),
  );
  protected readonly changed = computed(() => !sameChoice(this.choice(), this.stored()));
  protected readonly effortChanged = computed(
    () =>
      this.chosen()?.effort !==
      chosenModel(this.options(), this.task().task, this.stored())?.effort,
  );
  protected readonly quiet = computed(() =>
    this.agent() ? this.task().task === 'rejection_check' : this.choice().kind === 'off',
  );
  protected readonly efforts = computed<readonly Effort[]>(() => {
    const chosen = this.chosen();
    const offered = chosen?.option?.efforts ?? [];
    const effort = chosen?.effort;
    return effort && !offered.includes(effort) ? [effort, ...offered] : offered;
  });
  protected readonly cost = computed(() => taskCost(this.task(), this.chosen()?.option ?? null));
  protected readonly price = computed(() => {
    const cost = this.cost();
    return typeof cost === 'number' ? this.w().about(money(cost)) : '';
  });
  protected readonly priceTip = computed(() =>
    this.task().costPer === 'call' ? this.w().perCall : null,
  );
  protected readonly tip = computed(() => {
    const { task, stopsAtUsd } = this.task();
    const instead = this.agent() ? null : this.chosen()?.insteadOf;
    const parts = [this.w().taskTips[task]];
    if (stopsAtUsd !== null) parts.push(this.w().stopsAt(money(stopsAtUsd)));
    if (instead) parts.push(this.w().instead(instead));
    return parts.join(' ');
  });

  focusPicker(): void {
    this.picker()?.focus();
  }

  protected pick(picked: Picked): void {
    if (picked.kind === 'setUp') {
      this.setUp.emit(picked.provider);
      return;
    }
    if (picked.kind === 'off') {
      this.picked.emit({ kind: 'off' });
      return;
    }
    const chosen = this.chosen();
    // The same model picked again leaves a preset a preset.
    if (chosen?.provider === picked.provider && chosen.id === picked.model.id) return;
    this.choose(fixedChoice(picked.provider, picked.model, chosen?.effort ?? null));
  }

  protected pickEffort(event: Event): void {
    const chosen = this.chosen();
    if (!chosen) return;
    const effort = (event.target as HTMLSelectElement).value as Effort;
    this.choose({ kind: 'fixed', provider: chosen.provider, model: chosen.id, effort });
  }

  /** A choice by hand that comes to what a stored preset gives is that preset again, not a change. */
  private choose(choice: Choice): void {
    const stored = this.stored();
    const given =
      stored.kind === 'preset' ? chosenModel(this.options(), this.task().task, stored) : null;
    const same =
      choice.kind === 'fixed' &&
      given?.provider === choice.provider &&
      given.id === choice.model &&
      given.effort === choice.effort;
    this.picked.emit(same ? stored : choice);
  }
}
