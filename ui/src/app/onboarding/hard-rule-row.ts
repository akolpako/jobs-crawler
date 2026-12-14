import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  output,
} from '@angular/core';
import { I18n } from '../i18n/i18n';
import { ChipPicker } from '../shared/chip-picker/chip-picker';
import { Tip } from '../shared/tip/tip';
import {
  DEFAULT_LEVELS,
  failField,
  failText,
  flagText,
  HardRule,
  LEVELS,
  picked,
  ruleMessage,
  ruleName,
  RuleScope,
  shownGap,
  written,
} from './hard-rules';

/**
 * One rule of page 5. At rest: the name, the line of what it rejects (a button that opens the rule) and the switch.
 * Open: what the line is made of, the chips of Level and Languages or the field "Отсеять, если…", and the mark.
 * The row changes its own state in place; only opening and closing draw it again.
 */
@Component({
  selector: 'app-hard-rule-row',
  imports: [ChipPicker, Tip],
  template: `
    <div class="rule" [class.off]="!rule().on" [class.bad]="bad()" (focusout)="leave($event)">
      <div class="name">
        @if (own() && rule().open) {
          <input
            class="field"
            [id]="'rn-' + at()"
            [value]="rule().name"
            [placeholder]="w().ruleName"
            [attr.aria-label]="w().ruleName"
            [attr.aria-describedby]="'rmsg-' + at()"
            (input)="edit({ name: value($event) })"
            (keydown.enter)="$event.preventDefault(); close()"
          />
        } @else {
          <b>{{ name() }}</b>
        }
      </div>
      @if (rule().open) {
        <div class="edit">
          @if (chips(); as options) {
            <app-chip-picker
              [small]="true"
              [label]="rule().key === 'level' ? w().yourLevel : w().yourLanguages"
              [options]="options"
              [chosen]="rule().picks"
              (toggled)="pick($event)"
            />
            <p class="derived" aria-live="polite">
              <b class="k">{{ w().reject }}</b> {{ fail() || w().allLanguages }}
            </p>
          } @else {
            <label class="k fail" [for]="'rf-' + at()">{{
              rule().key === 'domain' ? w().rejectDomain : w().reject
            }}</label>
            <input
              class="field"
              [id]="'rf-' + at()"
              [value]="failValue()"
              [placeholder]="placeholder()"
              [attr.aria-describedby]="needs() ? 'rmsg-' + at() : null"
              (input)="edit({ fail: value($event) })"
              (keydown.enter)="$event.preventDefault(); close()"
            />
          }
          @if (needs()) {
            <p class="msg" [id]="'rmsg-' + at()" [attr.role]="bad() ? 'alert' : null">
              {{ message() }}
            </p>
          }
          @if (rule().markOpen) {
            <label class="k" [for]="'rg-' + at()">{{ w().flag }}</label>
            <input
              class="field"
              [id]="'rg-' + at()"
              [value]="flag()"
              [placeholder]="w().flagPlaceholder"
              [appTip]="w().flagHint"
              (input)="edit({ flag: value($event) })"
              (keydown.enter)="$event.preventDefault(); close()"
            />
            <p class="markrow">
              <button type="button" class="more" (click)="unmark()">{{ w().noFlag }}</button>
            </p>
          } @else {
            <p class="markrow">
              <button
                type="button"
                class="more"
                aria-expanded="false"
                [appTip]="w().flagHint"
                (click)="mark()"
              >
                {{ w().flagLink }}
              </button>
            </p>
          }
          <div class="acts">
            <button type="button" class="btn" (click)="close()">{{ w().done }}</button>
            @if (own()) {
              <button type="button" class="link" (click)="removed.emit()">{{ w().delete }}</button>
            }
          </div>
        </div>
      } @else {
        <button
          type="button"
          class="line"
          [class.flag]="flagOnly()"
          aria-expanded="false"
          (click)="open()"
        >
          <span>
            @if (flagOnly()) {
              <b class="k">{{ w().mark }}</b>{{ ' ' }}
            } @else {
              <span class="sr">{{ w().reject }} </span>
            }
            <span [class.todo]="!fail() && !flagOnly()">{{ line() }}</span><span class="sr"
              >. {{ w().edit }}</span
            ></span
          >
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg>
        </button>
      }
      <label class="switch">
        <input
          type="checkbox"
          role="switch"
          [checked]="rule().on"
          [attr.aria-label]="w().use(name())"
          (change)="toggle(checked($event))"
        />
      </label>
    </div>
  `,
  styleUrls: ['./switch.css'],
  styles: `
    :host {
      display: block;
    }
    .rule {
      display: grid;
      grid-template-columns: 144px minmax(0, 1fr) auto;
      grid-template-areas: 'name line switch';
      align-items: start;
      column-gap: 16px;
      padding: 8px 0;
      border-top: 1px solid var(--line);
    }
    .rule.bad {
      border-top-color: var(--red-line);
      box-shadow: 0 1px 0 var(--red-line);
    }
    .name {
      grid-area: name;
      display: flex;
      align-items: center;
      min-width: 0;
      min-height: 32px;
    }
    .name b {
      min-width: 0;
      font-size: var(--t-head);
      font-weight: 500;
      overflow-wrap: anywhere;
    }
    .name .field {
      width: 100%;
      padding: 4px 8px;
      font-weight: 500;
    }
    .rule > .switch {
      grid-area: switch;
      min-height: 32px;
    }
    .line {
      grid-area: line;
      display: flex;
      align-items: flex-start;
      gap: 8px;
      width: 100%;
      min-height: 32px;
      padding: 6px 8px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      text-align: left;
      cursor: pointer;
    }
    .line:hover {
      background: var(--panel-2);
    }
    .line:active {
      background: var(--nav-active);
    }
    .line:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .line > span {
      flex: 1;
      min-width: 0;
      overflow-wrap: anywhere;
    }
    .line svg {
      flex: none;
      width: 16px;
      height: 16px;
      margin-top: 2px;
      fill: none;
      stroke: var(--muted);
      stroke-width: 2;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .k {
      font-weight: 500;
    }
    .line .k,
    .derived .k {
      color: var(--red);
    }
    .line.flag,
    .line.flag .k {
      color: var(--muted);
    }
    .todo {
      color: var(--faint);
    }
    .rule.off .name b,
    .rule.off .line,
    .rule.off .line .k,
    .rule.off .derived,
    .rule.off .derived .k,
    .rule.off label.k.fail {
      color: var(--muted);
    }
    .edit {
      grid-area: line;
      display: flex;
      flex-direction: column;
      gap: 8px;
      min-width: 0;
      padding: 6px 8px 8px;
    }
    .edit .field {
      width: 100%;
      padding: 8px 12px;
    }
    .field {
      border-color: var(--edge);
    }
    .field:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .edit label.k {
      color: var(--muted);
    }
    .edit label.k.fail {
      color: var(--red);
    }
    .derived {
      min-height: 1lh;
      margin: 0;
    }
    .msg {
      min-height: 1lh;
      margin: 0;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .rule.bad .msg {
      color: var(--red);
    }
    .markrow {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 12px;
      margin: 0;
    }
    .more {
      min-height: 32px;
      padding: 4px 0;
      border: 0;
      background: none;
      color: var(--text);
      font: inherit;
      font-weight: 500;
      text-decoration: underline;
      text-decoration-color: var(--line-strong);
      text-underline-offset: 3px;
      cursor: pointer;
    }
    .more:hover {
      text-decoration-color: currentColor;
    }
    .more:active,
    .link:active {
      color: var(--accent-strong);
    }
    .acts {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-top: 4px;
    }
    .acts .btn {
      min-height: 32px;
      padding: 4px 16px;
    }
    .link {
      min-height: 32px;
      padding: 8px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      font-weight: 500;
      cursor: pointer;
    }
    .link:hover {
      color: var(--text);
    }
    .sr {
      position: absolute;
      width: 1px;
      height: 1px;
      overflow: hidden;
      clip: rect(0 0 0 0);
      white-space: nowrap;
    }
    @media (max-width: 899px) {
      .name,
      .rule > .switch,
      .line,
      .more,
      .link,
      .acts .btn,
      .name .field,
      .edit .field {
        min-height: 40px;
      }
    }
    @media (max-width: 640px) {
      .rule {
        grid-template-columns: minmax(0, 1fr) auto;
        grid-template-areas: 'name switch' 'line line';
      }
      .derived {
        min-height: 2lh;
      }
    }
  `,
})
export class HardRuleRow {
  private readonly t = inject(I18n).t;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);
  protected readonly w = computed(() => this.t().onboarding.rules);

  readonly rules = input.required<readonly HardRule[]>();
  /** The place of this rule in {@link rules}. */
  readonly at = input.required<number>();
  readonly scope = input.required<RuleScope>();
  /** What changed in the rule; the owner applies it to the rule as it stands then. */
  readonly changed = output<Partial<HardRule>>();
  readonly removed = output<void>();

  protected readonly rule = computed(() => this.rules()[this.at()]);
  protected readonly own = computed(() => this.rule().key === null);
  protected readonly name = computed(() => ruleName(this.rule(), this.w()));
  protected readonly fail = computed(() => failText(this.rule(), this.w(), this.scope()));
  protected readonly flag = computed(() => flagText(this.rule(), this.w(), this.scope()));
  protected readonly failValue = computed(() => failField(this.rule(), this.w(), this.scope()));
  protected readonly needs = computed(() => written(this.rule()));
  protected readonly bad = computed(() => shownGap(this.rules(), this.at(), this.w()));
  protected readonly message = computed(() => ruleMessage(this.rules(), this.at(), this.w()));
  /** The line at rest says what the rule marks: it rejects nothing and is not to be written. */
  protected readonly flagOnly = computed(
    () => !this.fail() && !!this.flag() && !this.needs() && !picked(this.rule()),
  );
  protected readonly line = computed(() => {
    if (this.fail()) return this.fail();
    if (this.flagOnly()) return this.flag();
    return this.rule().key === 'language' ? this.w().allLanguages : this.w().writeWhat;
  });
  protected readonly chips = computed(() => {
    const key = this.rule().key;
    if (key === 'level') return LEVELS;
    return key === 'language' ? this.scope().languages : null;
  });
  protected readonly placeholder = computed(() => {
    const key = this.rule().key;
    if (key === 'role' || key === 'domain') return this.w().placeholders[key];
    return this.own() ? this.w().placeholders.own : this.w().placeholders.other;
  });

  protected value(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  protected checked(event: Event): boolean {
    return (event.target as HTMLInputElement).checked;
  }

  protected edit(change: Partial<HardRule>): void {
    this.changed.emit(change);
  }

  protected toggle(on: boolean): void {
    const rule = this.rule();
    const empty = on && rule.key === 'level' && rule.picks.length === 0;
    this.edit(empty ? { on, picks: DEFAULT_LEVELS } : { on });
  }

  protected pick(option: string): void {
    const picks = this.rule().picks;
    const next = picks.includes(option) ? picks.filter((p) => p !== option) : [...picks, option];
    const off = this.rule().key === 'level' && next.length === 0;
    this.edit(off ? { picks: next, on: false } : { picks: next });
  }

  protected open(): void {
    this.edit({ open: true });
    this.focusAfter('app-chip-picker button, .edit .field');
  }

  protected close(): void {
    this.edit({ open: false, touched: true });
    this.focusAfter('.line');
  }

  protected mark(): void {
    this.edit({ markOpen: true });
    this.focusAfter(`#rg-${this.at()}`);
  }

  protected unmark(): void {
    this.edit({ flag: '', markOpen: false });
    this.focusAfter('.more');
  }

  /** An own rule shows what it lacks once the user has left it. */
  protected leave(event: FocusEvent): void {
    const to = event.relatedTarget as Node | null;
    if (this.rule().touched || !this.own() || (to && this.host.nativeElement.contains(to))) return;
    this.edit({ touched: true });
  }

  private focusAfter(selector: string): void {
    afterNextRender(
      () =>
        this.host.nativeElement
          .querySelector<HTMLElement>(selector)
          ?.focus({ preventScroll: true }),
      { injector: this.injector },
    );
  }
}
