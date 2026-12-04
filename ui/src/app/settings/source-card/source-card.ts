import { Component, computed, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { SourceBadge } from '../../api/source';
import { Pill } from '../../shared/pill/pill';

/** What a save of the card said: done, or what went wrong. */
export interface CardMessage {
  readonly kind: 'ok' | 'error';
  readonly text: string;
}

/**
 * One source in Settings: a bordered card with the badge, the name (the id in its tooltip), the pill No adapter for a
 * source without one and the switch "Collect", which alone says on or off, in its head. The lists are projected into
 * the body, the limits into `[limits]` across the whole card under it, the summary into `[foot]`. While
 * the card's draft differs from what is saved, the foot offers Discard and Save. A source without an adapter cannot
 * be switched on. The card keeps no draft: the page does.
 */
@Component({
  selector: 'app-source-card',
  imports: [Pill],
  template: `
    <section class="src" [class.dirty]="dirty()" [attr.aria-label]="name()">
      <div class="head">
        @if (badge(); as mark) {
          <span class="badge" [style.background]="mark.color" aria-hidden="true">{{
            mark.letter
          }}</span>
        } @else {
          <span class="badge none" aria-hidden="true">?</span>
        }
        <h3 [title]="id()">{{ name() }}</h3>
        @if (!adapter()) {
          <app-pill [text]="w().noAdapter" tone="warn" />
        }
        <span class="grow"></span>
        <label class="switch">
          <input
            type="checkbox"
            role="switch"
            [checked]="adapter() && enabled()"
            [disabled]="!adapter() || busy()"
            (change)="switched($event)"
          />
          {{ w().collect }}
        </label>
      </div>
      <div class="body"><ng-content /></div>
      <ng-content select="[limits]" />
      <div class="messages" aria-live="polite">
        @if (message(); as note) {
          <p class="msg" [class]="'notice-' + note.kind">{{ note.text }}</p>
        }
      </div>
      <div class="foot">
        <ng-content select="[foot]" />
        @if (dirty()) {
          <span class="grow"></span>
          <span class="actions">
            <button
              type="button"
              class="btn small"
              data-edit-handoff
              [disabled]="busy()"
              (click)="discard.emit()"
            >
              {{ w().discard }}
            </button>
            <button
              type="button"
              class="btn small primary"
              data-edit-handoff
              [disabled]="busy()"
              (click)="save.emit()"
            >
              {{ w().save }}
            </button>
          </span>
        }
      </div>
    </section>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
    }
    .src {
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      overflow: hidden;
      background: var(--panel);
    }
    .src.dirty {
      border-color: var(--accent-line);
    }
    .head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 12px;
      padding: 12px 14px;
    }
    .badge {
      display: grid;
      place-items: center;
      flex: none;
      width: 28px;
      height: 28px;
      border-radius: var(--r-m);
      color: #fff;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .badge.none {
      border: 1px dashed var(--line-strong);
      background: var(--panel-2);
      color: var(--muted);
    }
    h3 {
      min-width: 0;
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .grow {
      flex: 1;
    }
    .switch {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      font-size: var(--t-body);
      cursor: pointer;
    }
    .switch input {
      appearance: none;
      position: relative;
      width: 34px;
      height: 20px;
      margin: 0;
      border-radius: var(--r-l);
      background: var(--line-strong);
      cursor: pointer;
      transition: background 150ms var(--ease);
    }
    .switch input::after {
      content: '';
      position: absolute;
      top: 2px;
      left: 2px;
      width: 16px;
      height: 16px;
      border-radius: 50%;
      background: #fff;
      box-shadow: 0 1px 2px rgba(0, 0, 0, 0.25);
      transition: left 150ms var(--ease);
    }
    .switch input:checked {
      background: var(--btn);
    }
    .switch input:checked::after {
      left: 16px;
    }
    .switch input:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .switch input:disabled {
      opacity: 0.45;
      cursor: not-allowed;
    }
    .switch:has(input:disabled) {
      color: var(--muted);
      cursor: not-allowed;
    }
    .body {
      padding: 0 14px 12px;
    }
    .msg {
      margin: 12px 14px;
    }
    .foot {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 20px;
      padding: 10px 14px;
      border-top: 1px solid var(--line);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .actions {
      display: inline-flex;
      gap: 8px;
    }
    .btn.small {
      padding: 4px 10px;
      font-size: var(--t-meta);
    }
    @media (prefers-reduced-motion: reduce) {
      .switch input,
      .switch input::after {
        transition: none;
      }
    }
  `,
})
export class SourceCard {
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.sources.card);
  readonly id = input.required<string>();
  readonly name = input.required<string>();
  /** `null` for a source without an adapter. */
  readonly badge = input<SourceBadge | null>(null);
  /** Whether the server has an adapter for the source. */
  readonly adapter = input(true);
  /** The switch as the draft has it. */
  readonly enabled = input(false);
  /** The draft differs from what is saved. */
  readonly dirty = input(false);
  /** A save runs: the switch and the buttons wait. */
  readonly busy = input(false);
  readonly message = input<CardMessage | null>(null);

  /** The user flips the switch. */
  readonly toggled = output<boolean>();
  readonly save = output<void>();
  readonly discard = output<void>();

  protected switched(event: Event): void {
    this.toggled.emit((event.target as HTMLInputElement).checked);
  }
}
