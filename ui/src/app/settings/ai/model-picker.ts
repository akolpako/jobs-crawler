import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  Injector,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import {
  ModelOption,
  ModelOptions,
  ProviderKind,
  ProviderOption,
  TaskOption,
} from '../../api/model';
import { I18n } from '../../i18n/i18n';
import { focusWhenRendered } from '../../shared/focus';
import { menuStep } from '../../shared/menu-keys';
import { ProviderLogo } from '../../shared/provider-logo/provider-logo';
import { ChosenModel, isReady, lacksWebSearch, money, shortName, taskCost } from './task-models';

/** What was picked in the list: a model, no model, or a provider to set up first. */
export type Picked =
  | { readonly kind: 'model'; readonly provider: ProviderKind; readonly model: ModelOption }
  | { readonly kind: 'off' }
  | { readonly kind: 'setUp'; readonly provider: ProviderKind };

/** A longer list gets a field to search in. */
const LONG_LIST = 12;
const MARGIN = 8;
const GAP = 4;

/**
 * The button with the model of a task and the list it opens: the models of every provider with a key, a provider
 * without one to set up, and Off where the task may be off. The arrows, Home and End move, Enter picks, Esc closes.
 */
@Component({
  selector: 'app-model-picker',
  imports: [NgTemplateOutlet, ProviderLogo],
  template: `
    <button
      #button
      type="button"
      class="pick"
      aria-haspopup="listbox"
      [class.empty]="!chosen() && !off()"
      [class.changed]="changed()"
      [attr.aria-expanded]="open()"
      [attr.aria-label]="label()"
      [attr.aria-describedby]="describedBy()"
      (click)="show()"
    >
      @if (chosen(); as model) {
        <app-provider-logo [provider]="model.provider" />
      }
      <span class="v" [class.alone]="!chosen()">{{ value() }}</span>
      <svg viewBox="0 0 14 14" class="chevron" aria-hidden="true">
        <path d="M3.5 5.5L7 9l3.5-3.5" />
      </svg>
    </button>
    <div
      #menu
      popover
      tabindex="-1"
      class="menu"
      (toggle)="onToggle($event)"
      (keydown)="onKey($event)"
    >
      @if (open()) {
        @if (long()) {
          <input
            type="search"
            class="field"
            autocomplete="off"
            [attr.aria-label]="w().filter"
            [placeholder]="w().filter"
            [value]="query()"
            (input)="search($event)"
          />
        }
        <div role="listbox" [attr.aria-label]="name()">
          @for (group of groups(); track group.provider) {
            <div role="group" [attr.aria-label]="group.name">
              <div class="head" aria-hidden="true">
                <app-provider-logo [provider]="group.provider" />{{ group.name }}
              </div>
              @for (item of group.items; track item.model.id) {
                <button
                  type="button"
                  role="option"
                  tabindex="-1"
                  [attr.aria-selected]="item.selected"
                  [attr.aria-disabled]="item.unfit || null"
                  (click)="pickModel(group.provider, item)"
                >
                  <ng-container
                    [ngTemplateOutlet]="tick"
                    [ngTemplateOutletContext]="{ on: item.selected }"
                  />
                  <span>{{ item.name }}</span>
                  <small>{{ item.note }}</small>
                </button>
              }
            </div>
          }
          @if (nothingFound()) {
            <p class="nothing" role="status">{{ w().nothingFound }}</p>
          }
          @if (unready().length > 0) {
            <div role="group" [attr.aria-label]="w().notSetUp">
              <div class="head" aria-hidden="true">{{ w().notSetUp }}</div>
              @for (provider of unready(); track provider.provider) {
                <button
                  type="button"
                  role="option"
                  tabindex="-1"
                  aria-selected="false"
                  (click)="pick({ kind: 'setUp', provider: provider.provider })"
                >
                  <app-provider-logo [provider]="provider.provider" />
                  <span>{{ provider.name }}</span>
                  <small>{{ provider.state === 'missing' ? w().setUp : w().replaceKey }}</small>
                </button>
              }
            </div>
          }
          @if (task().mayBeOff) {
            <div role="group" [attr.aria-label]="w().off">
              <button
                type="button"
                role="option"
                tabindex="-1"
                [attr.aria-selected]="off()"
                (click)="pick({ kind: 'off' })"
              >
                <ng-container [ngTemplateOutlet]="tick" [ngTemplateOutletContext]="{ on: off() }" />
                <span>{{ w().off }}</span>
              </button>
            </div>
          }
        </div>
      }
    </div>
    <ng-template #tick let-on="on">
      <svg viewBox="0 0 14 14" class="tick" aria-hidden="true">
        @if (on) {
          <svg:path d="M2.5 7.5L5.5 10.5L11.5 3.5" />
        }
      </svg>
    </ng-template>
  `,
  styleUrl: './model-picker.css',
  host: {
    '(window:resize)': 'place()',
  },
})
export class ModelPicker {
  protected readonly w = computed(() => this.t().settings.aiPlan);
  private readonly t = inject(I18n).t;
  private readonly injector = inject(Injector);

  readonly task = input.required<TaskOption>();
  readonly options = input.required<ModelOptions>();
  /** The model of the task now; `null` for none. */
  readonly chosen = input.required<ChosenModel | null>();
  /** The task is off, which is a choice and not a missing one. */
  readonly off = input(false);
  /** It differs from the stored choice. */
  readonly changed = input(false);
  /** The element that says what is wrong with the choice. */
  readonly describedBy = input<string | null>(null);
  readonly picked = output<Picked>();

  private readonly button = viewChild.required<ElementRef<HTMLButtonElement>>('button');
  private readonly menu = viewChild.required<ElementRef<HTMLElement>>('menu');
  protected readonly open = signal(false);
  protected readonly query = signal('');

  protected readonly name = computed(() => this.w().tasks[this.task().task]);
  protected readonly value = computed(() => {
    if (this.off()) return this.w().off;
    return this.chosen()?.name ?? this.w().choose;
  });
  protected readonly label = computed(() => {
    const chosen = this.chosen();
    return `${this.name()}: ${this.value()}${chosen ? `, ${chosen.providerName}` : ''}`;
  });
  private readonly ready = computed(() => this.options().providers.filter(isReady));
  protected readonly unready = computed(() =>
    this.options().providers.filter((provider) => !isReady(provider)),
  );
  protected readonly long = computed(
    () => this.ready().reduce((sum, provider) => sum + provider.models.length, 0) > LONG_LIST,
  );
  protected readonly groups = computed(() =>
    this.ready()
      .map((provider) => ({
        provider: provider.provider,
        name: provider.name,
        items: this.items(provider),
      }))
      .filter((group) => group.items.length > 0),
  );
  protected readonly nothingFound = computed(
    () => this.query().trim() !== '' && this.groups().length === 0,
  );

  constructor() {
    const document = inject(DOCUMENT);
    const scrolled = () => this.place();
    // On a wide window the page scrolls inside the shell, and the scroll of an element does not bubble.
    document.addEventListener('scroll', scrolled, true);
    inject(DestroyRef).onDestroy(() => document.removeEventListener('scroll', scrolled, true));
  }

  focus(): void {
    this.button().nativeElement.focus();
  }

  protected show(): void {
    if (this.open()) return;
    const menu = this.menu().nativeElement;
    if (typeof menu.showPopover === 'function') menu.showPopover();
    // jsdom has no popovers; the list opens there all the same.
    else this.opened();
  }

  protected onToggle(event: Event): void {
    if ((event as ToggleEvent).newState === 'open') this.opened();
    else this.open.set(false);
  }

  /** Follows the button while the page moves under the open list. */
  protected place(): void {
    if (!this.open()) return;
    const menu = this.menu().nativeElement;
    const at = this.button().nativeElement.getBoundingClientRect();
    const below = at.bottom + GAP;
    const fits = below + menu.offsetHeight + MARGIN <= innerHeight;
    const right = innerWidth - menu.offsetWidth - MARGIN;
    menu.style.top = `${fits ? below : Math.max(MARGIN, at.top - menu.offsetHeight - GAP)}px`;
    menu.style.left = `${Math.max(MARGIN, Math.min(at.left, right))}px`;
  }

  protected onKey(event: KeyboardEvent): void {
    event.stopPropagation();
    if (event.key === 'Tab' || event.key === 'Escape') {
      event.preventDefault();
      this.hide();
      return;
    }
    const options = this.optionElements();
    const at = options.indexOf(event.target as HTMLElement);
    const inField = event.target instanceof HTMLInputElement;
    if (inField && event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    const next = menuStep(event.key, at, options.length);
    if (next === null) return;
    event.preventDefault();
    options[next]?.focus();
  }

  protected search(event: Event): void {
    this.query.set((event.target as HTMLInputElement).value);
  }

  protected pickModel(
    provider: ProviderKind,
    item: { readonly model: ModelOption; readonly unfit: boolean },
  ): void {
    if (!item.unfit) this.pick({ kind: 'model', provider, model: item.model });
  }

  protected pick(picked: Picked): void {
    this.hide();
    this.picked.emit(picked);
  }

  private opened(): void {
    this.query.set('');
    this.open.set(true);
    focusWhenRendered(this.injector, () => {
      this.place();
      const menu = this.menu().nativeElement;
      return (
        menu.querySelector<HTMLElement>('input') ??
        menu.querySelector<HTMLElement>('[aria-selected=true]') ??
        this.optionElements().at(0) ??
        null
      );
    });
  }

  private hide(): void {
    this.menu().nativeElement.hidePopover?.();
    this.open.set(false);
    this.focus();
  }

  private optionElements(): HTMLElement[] {
    return [...this.menu().nativeElement.querySelectorAll<HTMLElement>('[role=option]')];
  }

  private items(provider: ProviderOption) {
    const query = this.query().trim().toLowerCase();
    return provider.models
      .filter((model) => `${model.name} ${model.id}`.toLowerCase().includes(query))
      .map((model) => {
        const unfit = lacksWebSearch(this.task(), provider, model);
        const chosen = this.chosen();
        return {
          model,
          unfit,
          name: shortName(model.name),
          note: unfit ? this.w().noWebSearch : this.price(model),
          selected: chosen?.provider === provider.provider && chosen.id === model.id,
        };
      });
  }

  private price(model: ModelOption): string {
    const cost = taskCost(this.task(), model);
    if (cost === null) return '';
    return cost === 'unknown' ? this.w().noPrice : this.w().about(money(cost));
  }
}
