import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { Language, LANGUAGES } from '../i18n/language';

/** Each language by its own name, the same in every interface. */
const OWN_NAMES: Readonly<Record<Language, string>> = {
  en: 'English',
  de: 'Deutsch',
  ru: 'Русский',
};

/**
 * The main language: the interface, the server's messages and the agent's texts. A pick is saved at once with the
 * whole settings, as one more pick undoes it, and the interface follows when the server has it.
 */
@Component({
  selector: 'app-language-page',
  template: `
    <div class="screen-head">
      <div>
        <h2>{{ t().settings.parts.language }}</h2>
        <p>{{ words().lead }}</p>
      </div>
    </div>
    @if (loadError(); as error) {
      <div class="load-error" role="alert">
        <h3>{{ words().loadFailed }}</h3>
        <p>{{ error }}</p>
        <button type="button" class="btn" (click)="settings.reload()">
          {{ t().common.retry }}
        </button>
      </div>
    } @else if (settings.isLoading() && !settings.hasValue()) {
      <p class="note" role="status">{{ t().common.loading }}</p>
    } @else {
      <section class="card" [attr.aria-label]="words().card">
        <h3 class="card-head" id="language-card">{{ words().card }}</h3>
        <div role="radiogroup" aria-labelledby="language-card">
          @for (option of options(); track option.code) {
            <label class="row" [class.off]="disabled()">
              <input
                type="radio"
                name="language"
                [value]="option.code"
                [checked]="chosen() === option.code"
                [disabled]="disabled()"
                (change)="pick(option.code)"
              />
              <span [attr.lang]="option.code"
                >{{ option.own }}
                @if (option.here) {
                  <span class="here" [attr.lang]="language()">· {{ option.here }}</span>
                }
              </span>
            </label>
          }
        </div>
      </section>
      <div aria-live="polite">
        @if (missing()) {
          <p class="note">{{ words().noSettings }}</p>
        }
        @if (message(); as note) {
          <p class="message" [class]="'notice-' + note.kind">{{ note.text }}</p>
        }
      </div>
      <ul class="notes">
        <li>
          <b>{{ words().follow }}</b> {{ words().followText }}
        </li>
        <li>
          <b>{{ words().stay }}</b> {{ words().stayText }}
        </li>
      </ul>
    }
  `,
  styles: `
    :host {
      display: block;
      max-width: 760px;
    }
    .card {
      margin-top: 20px;
      overflow: hidden;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel);
    }
    .card-head {
      margin: 0;
      padding: 10px 14px;
      border-bottom: 1px solid var(--line);
      background: var(--panel-2);
      font-size: var(--t-body);
      font-weight: 500;
    }
    .row {
      display: flex;
      align-items: center;
      gap: 10px;
      padding: 12px 14px;
      font-size: var(--t-body);
      cursor: pointer;
    }
    .row + .row {
      border-top: 1px solid var(--line);
    }
    .row:hover {
      background: var(--panel-2);
    }
    .row.off {
      color: var(--muted);
      cursor: default;
    }
    .row input {
      width: 16px;
      height: 16px;
      margin: 0;
      accent-color: var(--accent);
    }
    .here {
      color: var(--muted);
    }
    .message,
    .note {
      margin-top: 12px;
    }
    .notes {
      display: grid;
      gap: 6px;
      margin: 12px 0 0;
      padding: 0;
      list-style: none;
      color: var(--muted);
      font-size: var(--t-body);
      line-height: 1.5;
    }
    .notes b {
      color: var(--text);
      font-weight: 500;
    }
    .load-error {
      margin-top: 20px;
      padding: 36px 20px;
      border: 1px dashed var(--line-strong);
      border-radius: var(--r-l);
      text-align: center;
    }
    .load-error p {
      margin: 4px auto 14px;
      color: var(--muted);
      font-size: var(--t-body);
    }
  `,
})
export class LanguagePage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly language = this.i18n.language;
  protected readonly words = computed(() => this.t().settings.language);

  protected readonly settings = this.api.settings();
  /** No settings are stored yet: nothing to save the language into. */
  protected readonly missing = computed(() => {
    const error = this.settings.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    return error && !this.missing() ? problemMessage(error, this.t().problem) : null;
  });

  protected readonly saving = signal(false);
  protected readonly disabled = computed(() => this.saving() || !this.settings.hasValue());
  /** The radio that is on: the stored language, or the one being saved. */
  protected readonly chosen = linkedSignal<Language>(() =>
    this.settings.hasValue() ? this.settings.value().language : this.language(),
  );
  protected readonly options = computed(() => {
    const formats = this.i18n.formats();
    return LANGUAGES.map((code) => {
      const here = formats.languageName(code);
      return { code, own: OWN_NAMES[code], here: here === OWN_NAMES[code] ? null : here };
    });
  });
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);

  protected async pick(language: Language): Promise<void> {
    if (!this.settings.hasValue()) return;
    const current = this.settings.value();
    this.chosen.set(language);
    this.message.set(null);
    this.saving.set(true);
    try {
      const saved = await this.api.saveSettings({ ...current, language });
      this.settings.value.set(saved);
      await this.i18n.use(saved.language);
      this.message.set({ kind: 'ok', text: this.words().saved });
    } catch (error) {
      this.chosen.set(current.language);
      this.message.set({ kind: 'error', text: this.refusal(error) });
      if (error instanceof HttpErrorResponse && error.status === 409) this.settings.reload();
    } finally {
      this.saving.set(false);
    }
  }

  private refusal(error: unknown): string {
    const text = problemMessage(error, this.t().problem);
    return error instanceof HttpErrorResponse && error.status === 409
      ? this.words().conflict(text)
      : text;
  }
}
