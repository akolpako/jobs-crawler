import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { JobsApi } from '../../api/jobs-api';
import { ModelKey } from '../../api/model';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { Confirm } from '../../shared/confirm/confirm';
import { Question } from '../../shared/confirm/question';
import { focusWhenRendered } from '../../shared/focus';
import { WriteControl } from '../../shared/writes';

/**
 * The key of the provider, saved apart from the form of the models. Without a key it is a password field; once saved
 * it is one line with Replace, Delete and Check key, and the whole key is never shown again. The server asks the
 * provider before it stores a key: a refused one stays in the form with the refusal at the field, one the provider
 * could not be asked about is stored as not checked. Check key asks again about the stored key; the server stores a
 * refusal or an unreachable provider then too, so the card reads the key again and shows the outcome from it.
 */
@Component({
  selector: 'app-ai-key-card',
  imports: [Confirm, WriteControl],
  template: `
    <section class="sec" [attr.aria-label]="w().title">
      <div class="sec-head">
        <h3>{{ w().title }}</h3>
      </div>
      <div class="sec-body">
        @if (!key().set || replacing()) {
          <form class="key-form" (submit)="saveKey($event)">
            <label class="field-group">
              <span class="field-label">{{ key().set ? w().newField : w().field }}</span>
              <input
                #field
                class="field mono-in"
                type="password"
                autocomplete="off"
                spellcheck="false"
                [attr.aria-invalid]="refusal() ? 'true' : null"
                [attr.aria-describedby]="refusal() ? 'ai-key-error ai-key-hint' : 'ai-key-hint'"
                [readOnly]="busy()"
                [value]="typed()"
                (input)="type(field.value)"
              />
            </label>
            <button
              type="submit"
              class="btn primary"
              [appWrite]="busy()"
              [disabled]="!typed().trim()"
            >
              {{ w().save }}
            </button>
            @if (key().set) {
              <button type="button" class="btn" [appWrite]="busy()" (click)="cancel()">
                {{ w().cancel }}
              </button>
            }
          </form>
          <div class="key-answer" aria-live="polite">
            @if (saving()) {
              <p class="result">{{ w().checking }}</p>
            } @else if (refusal(); as text) {
              <p class="notice-error" id="ai-key-error">{{ text }}</p>
            }
          </div>
          <p class="note" id="ai-key-hint">{{ w().hint }}</p>
          @if (key().set) {
            <p class="note">{{ w().stays }}</p>
          }
        } @else {
          <div class="key-line">
            <span>
              @if (key().checkOutcome === 'rejected') {
                <b class="refused">{{ w().notAccepted }}</b>
              } @else {
                <b class="set">{{ w().set }}</b>
              }
              · <code>…{{ key().hint }}</code>
              @if (key().savedAt; as savedAt) {
                · {{ w().saved(formats().date(savedAt)) }}
              }
            </span>
            <span class="acts">
              <button
                #replaceButton
                type="button"
                class="btn"
                [appWrite]="busy()"
                (click)="replace()"
              >
                {{ w().replace }}
              </button>
              <button type="button" class="btn danger" [appWrite]="busy()" (click)="askDelete()">
                {{ w().delete }}
              </button>
            </span>
          </div>
          <div class="check">
            <button
              #checkButton
              type="button"
              class="btn"
              aria-describedby="ai-key-result"
              [appWrite]="busy()"
              (click)="check()"
            >
              {{ w().check }}
            </button>
            <span class="result" id="ai-key-result" [class]="outcome()?.kind ?? ''" role="status">{{
              outcome()?.text ?? ''
            }}</span>
          </div>
        }
        <div aria-live="polite">
          @if (message(); as note) {
            <p class="message" [class]="'notice-' + note.kind">{{ note.text }}</p>
          }
        </div>
      </div>
    </section>
    @if (question(); as asked) {
      <app-confirm [question]="asked" (answered)="answerDelete($event)" />
    }
  `,
  styleUrl: './ai-key-card.css',
})
export class AiKeyCard {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly formats = this.i18n.formats;
  protected readonly w = computed(() => this.t().settings.ai.key);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly field = viewChild<ElementRef<HTMLInputElement>>('field');
  private readonly checkButton = viewChild<ElementRef<HTMLButtonElement>>('checkButton');
  private readonly replaceButton = viewChild<ElementRef<HTMLButtonElement>>('replaceButton');

  readonly key = input.required<ModelKey>();
  /** How many models the provider gave the key at its last check. */
  readonly models = input.required<number>();
  /** The key as the server has it now, after a save, a check or a delete. */
  readonly changed = output<ModelKey>();

  protected readonly typed = signal('');
  protected readonly replacing = signal(false);
  protected readonly checking = signal(false);
  protected readonly saving = signal(false);
  protected readonly busy = computed(() => this.checking() || this.saving());
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** The server's words of a key it did not take, said at the field until the key typed changes. */
  protected readonly refusal = signal<string | null>(null);
  protected readonly question = signal<Question | null>(null);

  protected readonly outcome = computed<{ kind: string; text: string } | null>(() => {
    if (this.checking()) return { kind: '', text: this.w().checking };
    const key = this.key();
    switch (key.checkOutcome) {
      case 'accepted':
        return {
          kind: 'ok',
          text: this.w().accepted(this.models(), this.formats().dateTime(key.checkedAt ?? '')),
        };
      case 'rejected':
        return { kind: 'bad', text: this.w().rejected };
      case 'unreachable':
        return { kind: 'warn', text: this.w().unreachable };
      case null:
        return null;
    }
  });

  protected type(value: string): void {
    this.typed.set(value);
    this.refusal.set(null);
  }

  protected replace(): void {
    this.message.set(null);
    this.type('');
    this.replacing.set(true);
    this.focus(this.field);
  }

  protected cancel(): void {
    this.type('');
    this.message.set(null);
    this.replacing.set(false);
    this.focus(this.replaceButton);
  }

  protected async saveKey(event: Event): Promise<void> {
    event.preventDefault();
    const value = this.typed().trim();
    if (!value || this.busy()) return;
    this.message.set(null);
    this.refusal.set(null);
    this.saving.set(true);
    try {
      const saved = await this.api.saveModelKey(value);
      const held = this.holdsFocus();
      this.changed.emit(saved);
      this.typed.set('');
      this.replacing.set(false);
      if (held) this.focus(this.checkButton);
    } catch (error) {
      this.sayUnsaved(error);
    } finally {
      this.saving.set(false);
    }
  }

  /** A 400 is about the key typed and is said at its field; anything else is a failure of the save. */
  private sayUnsaved(error: unknown): void {
    const text = problemMessage(error, this.t().problem);
    if (error instanceof HttpErrorResponse && error.status === 400) {
      this.refusal.set(text);
      return;
    }
    this.message.set({ kind: 'error', text });
  }

  private holdsFocus(): boolean {
    return this.host.contains(this.host.ownerDocument.activeElement);
  }

  /** What had the focus is gone with the form or the line of the key: the next control takes it. */
  private focus(control: () => ElementRef<HTMLElement> | undefined): void {
    focusWhenRendered(this.injector, () => control()?.nativeElement ?? null);
  }

  protected async check(): Promise<void> {
    if (this.busy()) return;
    this.message.set(null);
    this.checking.set(true);
    try {
      this.changed.emit(await this.api.checkModelKey());
    } catch (error) {
      await this.afterRefusedCheck(error);
    } finally {
      this.checking.set(false);
    }
  }

  /** A refusal and an unreachable provider are outcomes the server stored; anything else is said as it is. */
  private async afterRefusedCheck(error: unknown): Promise<void> {
    if (error instanceof HttpErrorResponse && (error.status === 400 || error.status === 503)) {
      try {
        this.changed.emit(await this.api.readModelKey());
        return;
      } catch (reread) {
        this.message.set({ kind: 'error', text: problemMessage(reread, this.t().problem) });
        return;
      }
    }
    this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
  }

  protected askDelete(): void {
    this.question.set({
      title: this.w().deleteTitle,
      text: this.w().deleteText,
      confirm: this.w().delete,
    });
  }

  protected async answerDelete(yes: boolean): Promise<void> {
    this.question.set(null);
    if (!yes) return;
    this.message.set(null);
    this.saving.set(true);
    try {
      const deleted = await this.api.deleteModelKey();
      const held = this.holdsFocus();
      this.changed.emit(deleted);
      this.message.set({ kind: 'ok', text: this.w().deleted });
      if (held) this.focus(this.field);
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
    } finally {
      this.saving.set(false);
    }
  }
}
