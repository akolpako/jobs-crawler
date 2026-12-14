import {
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { I18n } from '../i18n/i18n';
import { ChipPicker } from '../shared/chip-picker/chip-picker';
import { holds, norm } from './words';

/** A group of chips a list offers. */
export interface WordGroup {
  readonly label: string;
  readonly words: readonly string[];
  /** Waits closed behind its label until the user opens it or one of its words is chosen. */
  readonly folded?: boolean;
}

const FLASH_MS = 1500;

/**
 * A list of words of pages 3 and 4: the chips it offers in groups, the field to add one's own and "Свои слова", which
 * holds only what was typed into this very field. A typed word the chips offer chooses that chip instead; a word
 * typed twice is not added again; either is outlined for a moment.
 */
@Component({
  selector: 'app-word-list',
  imports: [ChipPicker],
  template: `
    @for (group of groups(); track group.label) {
      @if (group.folded) {
        <details class="fold" [open]="isOpen(group)" (toggle)="folded(group, $event)">
          <summary>
            {{ group.label }}
            <svg viewBox="0 0 16 16" aria-hidden="true"><path d="M4 6l4 4 4-4" /></svg>
          </summary>
          <app-chip-picker
            [label]="group.label"
            [quiet]="true"
            [options]="group.words"
            [chosen]="chosen()"
            [warned]="warned()"
            [flash]="flash()"
            (toggled)="toggled.emit($event)"
          />
        </details>
      } @else {
        <app-chip-picker
          [label]="group.label"
          [options]="group.words"
          [chosen]="chosen()"
          [warned]="warned()"
          [flash]="flash()"
          (toggled)="toggled.emit($event)"
        />
      }
    }
    <div class="add">
      <input
        #field
        class="field"
        [class.bad]="!!why()"
        [id]="name()"
        [placeholder]="w().add"
        [attr.aria-label]="w().addLabel"
        [attr.aria-invalid]="why() ? 'true' : null"
        [attr.aria-describedby]="why() ? name() + '-why' : null"
        (input)="typing()"
        (keydown.enter)="$event.preventDefault(); add()"
      />
      <button type="button" class="btn" (click)="add()">{{ w().addButton }}</button>
    </div>
    @if (why()) {
      <p class="why" [id]="name() + '-why'">{{ why() }}</p>
    }
    @if (own().length) {
      <div class="own">
        <span class="label">{{ w().own }}</span>
        @for (word of own(); track word) {
          <span class="tag" [class.warned]="isWarned(word)" [class.flash]="flash() === key(word)"
            >{{ word
            }}<button type="button" [attr.aria-label]="w().remove(word)" (click)="remove(word)">
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18" /></svg>
            </button>
          </span>
        }
      </div>
    }
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      gap: 12px;
    }
    .add {
      display: flex;
      gap: 8px;
    }
    .add .field {
      flex: 1;
      min-width: 0;
      padding: 8px 12px;
      border-color: var(--edge);
    }
    .add .field:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .add .field.bad {
      border-color: var(--red);
    }
    .add .btn {
      padding: 8px 16px;
    }
    .why {
      margin: -4px 0 0;
      color: var(--red);
      font-size: var(--t-meta);
    }
    .own {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      min-height: 32px;
    }
    .label {
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .fold summary {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      min-height: 24px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      list-style: none;
      cursor: pointer;
    }
    .fold summary::-webkit-details-marker {
      display: none;
    }
    .fold summary:hover {
      color: var(--text);
    }
    .fold[open] summary {
      margin-bottom: 8px;
    }
    .fold svg {
      width: 16px;
      height: 16px;
      fill: none;
      stroke: currentColor;
      stroke-width: 1.5;
      stroke-linecap: round;
      stroke-linejoin: round;
      transform: rotate(-90deg);
    }
    .fold[open] svg {
      transform: none;
    }
    .tag {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 4px 4px 4px 12px;
      border: 1px solid var(--accent-line);
      border-radius: 999px;
      background: var(--accent-soft);
      color: var(--accent-strong);
      font-size: var(--t-body);
    }
    .tag.warned {
      border-color: var(--minus);
      background: var(--minus-soft);
      color: var(--minus);
    }
    .tag.flash {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .tag button {
      display: grid;
      place-items: center;
      width: 24px;
      height: 24px;
      padding: 0;
      border: 0;
      border-radius: 50%;
      background: none;
      color: inherit;
      cursor: pointer;
    }
    .tag button:hover {
      background: var(--panel);
    }
    @media (max-width: 899px) {
      .add .field,
      .add .btn,
      .fold summary {
        min-height: 40px;
      }
      .tag button {
        position: relative;
      }
      .tag button::before {
        content: '';
        position: absolute;
        inset: -8px;
      }
    }
    .tag svg {
      width: 14px;
      height: 14px;
      fill: none;
      stroke: currentColor;
      stroke-width: 2;
      stroke-linecap: round;
    }
  `,
})
export class WordList {
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().onboarding.words);

  /** The id of the add field, unique on the page. */
  readonly name = input.required<string>();
  readonly groups = input.required<readonly WordGroup[]>();
  readonly chosen = input.required<readonly string[]>();
  /** The words typed into this field. */
  readonly own = input.required<readonly string[]>();
  readonly warned = input<readonly string[]>([]);
  /** Why a typed word is refused; empty when it is taken. */
  readonly check = input<(word: string) => string>(() => '');
  readonly toggled = output<string>();
  /** A new word of the user's own. */
  readonly added = output<string>();
  readonly removed = output<string>();
  /** Why the field refuses what it holds; empty once it holds nothing wrong. */
  readonly refused = output<string>();

  private readonly field = viewChild.required<ElementRef<HTMLInputElement>>('field');
  protected readonly why = signal('');
  protected readonly flash = signal('');
  private readonly opened = signal<ReadonlySet<string>>(new Set());
  private timer: ReturnType<typeof setTimeout> | undefined;
  protected readonly key = norm;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  /** A folded group the user opened stays open. */
  protected isOpen(group: WordGroup): boolean {
    return this.opened().has(group.label) || group.words.some((w) => holds(this.chosen(), w));
  }

  protected folded(group: WordGroup, event: Event): void {
    const open = (event.target as HTMLDetailsElement).open;
    this.opened.update((labels) => {
      const next = new Set(labels);
      if (open) next.add(group.label);
      else next.delete(group.label);
      return next;
    });
  }

  protected isWarned(word: string): boolean {
    return holds(this.warned(), word);
  }

  protected typing(): void {
    if (this.why()) this.say('');
  }

  protected add(): void {
    const input = this.field().nativeElement;
    const word = input.value.trim();
    if (!word) return;
    const why = this.check()(word);
    if (why) {
      this.say(why);
      return;
    }
    input.value = '';
    const offered = this.groups()
      .flatMap((g) => g.words)
      .find((w) => norm(w) === norm(word));
    if (offered) {
      if (!holds(this.chosen(), offered)) this.toggled.emit(offered);
      this.outline(word);
      return;
    }
    if (holds(this.own(), word)) {
      this.outline(word);
      return;
    }
    this.added.emit(word);
  }

  protected remove(word: string): void {
    this.removed.emit(word);
    this.field().nativeElement.focus({ preventScroll: true });
  }

  private say(why: string): void {
    this.why.set(why);
    this.refused.emit(why);
  }

  private outline(word: string): void {
    clearTimeout(this.timer);
    this.flash.set(norm(word));
    this.timer = setTimeout(() => this.flash.set(''), FLASH_MS);
  }
}
