import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { JobsApi } from '../../api/jobs-api';
import { ModelKey } from '../../api/model';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { Confirm } from '../../shared/confirm/confirm';
import { Question } from '../../shared/confirm/question';
import { WriteControl } from '../../shared/writes';

/**
 * The key of the provider, saved apart from the form of the models. Without a key it is a password field; once saved
 * it is one line with Replace, Delete and Check key, and the whole key is never shown again. Saving checks the key at
 * once. A refused or unreachable check is stored by the server too, so the card reads the key again and shows the
 * outcome from it.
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
                aria-describedby="ai-key-hint"
                [disabled]="busy()"
                [value]="typed()"
                (input)="typed.set(field.value)"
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
          <p class="note" id="ai-key-hint">{{ w().hint }}</p>
          @if (key().set) {
            <p class="note">{{ w().stays }}</p>
          }
        } @else {
          <div class="key-line">
            <span>
              <b class="set">{{ w().set }}</b> · <code>…{{ key().hint }}</code>
              @if (key().savedAt; as savedAt) {
                · {{ w().saved(formats().date(savedAt)) }}
              }
            </span>
            <span class="acts">
              <button type="button" class="btn" [appWrite]="busy()" (click)="replace()">
                {{ w().replace }}
              </button>
              <button type="button" class="btn danger" [appWrite]="busy()" (click)="askDelete()">
                {{ w().delete }}
              </button>
            </span>
          </div>
          <div class="check">
            <button type="button" class="btn" [appWrite]="busy()" (click)="check()">
              {{ w().check }}
            </button>
            <span class="result" [class]="outcome()?.kind ?? ''" role="status">{{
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
  styleUrl: './ai-page.css',
})
export class AiKeyCard {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly formats = this.i18n.formats;
  protected readonly w = computed(() => this.t().settings.ai.key);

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

  protected replace(): void {
    this.message.set(null);
    this.typed.set('');
    this.replacing.set(true);
  }

  protected cancel(): void {
    this.typed.set('');
    this.replacing.set(false);
  }

  protected async saveKey(event: Event): Promise<void> {
    event.preventDefault();
    const value = this.typed().trim();
    if (!value || this.busy()) return;
    this.message.set(null);
    this.saving.set(true);
    try {
      this.changed.emit(await this.api.saveModelKey(value));
      this.typed.set('');
      this.replacing.set(false);
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
      return;
    } finally {
      this.saving.set(false);
    }
    await this.check();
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
      this.changed.emit(await this.api.deleteModelKey());
      this.message.set({ kind: 'ok', text: this.w().deleted });
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
    } finally {
      this.saving.set(false);
    }
  }
}
