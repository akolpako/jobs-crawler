import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../i18n/i18n';
import { SourceBadge } from '../../api/source';
import { SaveConflict } from '../../shared/save-conflict/save-conflict';
import { WriteControl } from '../../shared/writes';

/** What a save of the card said: done, or what went wrong. */
export interface CardMessage {
  readonly kind: 'ok' | 'error';
  readonly text: string;
}

/** `problem` says why the model checks no card; `null` when it can. */
export interface CardCheckModel {
  readonly problem: string | null;
}

/**
 * One source in Settings: a bordered card with the badge, the name and the switch "Collect", which alone says on or
 * off, in its head. The lists are projected into the body; under it stands the switch of the card check, which says why
 * when the model cannot check. The limits go into `[limits]` across the whole card, the summary into `[foot]`. While
 * the card's draft differs from what is saved, the foot offers Discard and Save. A source without an adapter cannot be
 * switched on. The card keeps no draft: the page does.
 */
@Component({
  selector: 'app-source-card',
  imports: [SaveConflict, WriteControl, RouterLink],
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
        <div class="title">
          <h3 tabindex="-1" [attr.data-title]="id()">{{ name() }}</h3>
          @if (terms(); as page) {
            <a
              class="terms"
              [href]="page"
              target="_blank"
              rel="noopener"
              [attr.aria-label]="sites().termsOf(name())"
              >{{ sites().terms }}</a
            >
          }
        </div>
        <label class="switch">
          <input
            type="checkbox"
            role="switch"
            [checked]="adapter() && enabled()"
            [disabled]="!adapter()"
            [appWrite]="busy()"
            (change)="switched($event)"
          />
          {{ w().collect }}
        </label>
      </div>
      <div class="body"><ng-content /></div>
      @if (adapter() && cardCheckModel(); as model) {
        <div class="check">
          <label class="switch">
            <input
              type="checkbox"
              role="switch"
              [checked]="cardCheck()"
              [appWrite]="busy()"
              [attr.aria-describedby]="id() + '-check-about'"
              (change)="cardCheckSwitched($event)"
            />
            {{ w().cardCheck }}
          </label>
          <div class="about" [id]="id() + '-check-about'">
            <p>{{ w().cardCheckSends }}</p>
            @if (model.problem; as problem) {
              <p>
                {{ problem }}
                <a class="link" routerLink="/settings/ai">{{ w().aiSettings }}</a>
              </p>
            }
          </div>
        </div>
      }
      <ng-content select="[limits]" />
      <div class="messages" aria-live="polite">
        @if (message(); as note) {
          <p
            class="msg"
            tabindex="-1"
            [attr.data-note]="id()"
            [class]="'notice-' + note.kind"
            [textContent]="note.text"
          ></p>
        }
      </div>
      @if (conflict(); as text) {
        <app-save-conflict class="refused" [text]="text" (reloaded)="reloaded.emit()" />
      }
      <div class="foot">
        <ng-content select="[foot]" />
        @if (dirty()) {
          <span class="grow"></span>
          <span class="actions">
            <button
              type="button"
              class="btn small"
              data-edit-handoff
              [appWrite]="busy()"
              (click)="discard.emit()"
            >
              {{ w().discard }}
            </button>
            <button
              type="button"
              class="btn small primary"
              data-edit-handoff
              [appWrite]="busy()"
              [disabled]="conflict() !== null"
              (click)="save.emit()"
            >
              {{ w().save }}
            </button>
          </span>
        }
      </div>
    </section>
  `,
  styleUrl: '../switch.css',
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
    /* The link stands by the switch, and goes under the name where the line is too narrow for both. */
    .title {
      display: flex;
      flex: 1;
      flex-wrap: wrap;
      justify-content: space-between;
      align-items: center;
      column-gap: 12px;
      min-width: 0;
    }
    .terms {
      display: inline-flex;
      align-items: center;
      min-height: 32px;
      margin-block: -6px;
      color: var(--muted);
      font-size: var(--t-body);
      text-decoration: underline;
      text-decoration-color: var(--line-strong);
      text-underline-offset: 3px;
    }
    .terms:hover {
      color: var(--text);
      text-decoration-color: currentColor;
    }
    @media (max-width: 899px) {
      .terms {
        min-height: 40px;
        margin-block: 0;
      }
    }
    .body {
      padding: 0 14px 12px;
    }
    .check {
      padding: 0 14px 12px;
    }
    .about {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .about p {
      margin: 4px 0 0;
    }
    .msg,
    .refused {
      margin: 12px 14px;
    }
    .foot:empty {
      display: none;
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
  /** The words of the link to the terms are those of the onboarding. */
  protected readonly sites = computed(() => this.t().onboarding.sites);
  readonly id = input.required<string>();
  readonly name = input.required<string>();
  /** `null` for a source without an adapter. */
  readonly badge = input<SourceBadge | null>(null);
  /** The page of the site's terms of use; `null` when the source declares none. */
  readonly terms = input<string | null>(null);
  /** Whether the server has an adapter for the source. */
  readonly adapter = input(true);
  /** The switch as the draft has it. */
  readonly enabled = input(false);
  /** The switch of the card check as the draft has it. */
  readonly cardCheck = input(false);
  /** The model of the card check; `null` while it is unknown, which leaves the card check out. */
  readonly cardCheckModel = input<CardCheckModel | null>(null);
  /** The draft differs from what is saved. */
  readonly dirty = input(false);
  /** A write of this source is on its way: the switches and the buttons take no press. */
  readonly busy = input(false);
  readonly message = input<CardMessage | null>(null);
  /** The server's words of a save refused as stale: the save waits until the source is read again. */
  readonly conflict = input<string | null>(null);

  /** The user flips the switch. */
  readonly toggled = output<boolean>();
  /** The user flips the switch of the card check. */
  readonly cardCheckToggled = output<boolean>();
  readonly save = output<void>();
  readonly discard = output<void>();
  readonly reloaded = output<void>();

  protected switched(event: Event): void {
    this.toggled.emit((event.target as HTMLInputElement).checked);
  }

  protected cardCheckSwitched(event: Event): void {
    this.cardCheckToggled.emit((event.target as HTMLInputElement).checked);
  }
}
