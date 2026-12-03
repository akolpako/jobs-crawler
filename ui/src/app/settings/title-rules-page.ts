import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { form, FormField, submit } from '@angular/forms/signals';
import { JobsApi } from '../api/jobs-api';
import { Settings, TitleRules } from '../api/settings';
import { TitleAudit } from './title-audit/title-audit';
import { problemMessage } from '../api/problem';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';

/** One word per line, as the text areas show the lists. */
interface TitleRulesText {
  pass: string;
  fail: string;
  overrides: string;
}

export function toText(rules: TitleRules | undefined): TitleRulesText {
  return {
    pass: rules?.pass.join('\n') ?? '',
    fail: rules?.fail.join('\n') ?? '',
    overrides: rules?.overrides.join('\n') ?? '',
  };
}

/** Lines become words: trimmed, blank lines dropped. */
export function toWords(text: string): string[] {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== '');
}

export function toRules(text: TitleRulesText): TitleRules {
  return { pass: toWords(text.pass), fail: toWords(text.fail), overrides: toWords(text.overrides) };
}

/** The lists of the form whose words differ from the saved ones. */
export function titleRulesChanges(text: TitleRulesText, saved: TitleRules): number {
  return (['pass', 'fail', 'overrides'] as const).filter(
    (list) => toWords(text[list]).join('\n') !== saved[list].join('\n'),
  ).length;
}

/**
 * The title filter words and their audit on the stored titles. Saving does not re-check stored vacancies: the next
 * collection applies the words to `title_rejected` again. Before a save the page counts what the draft would change,
 * once a field is left, so typing sends no requests.
 */
@Component({
  selector: 'app-title-rules-page',
  imports: [FormField, TitleAudit],
  templateUrl: './title-rules-page.html',
})
export class TitleRulesPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);

  protected readonly settings = this.api.settings();
  protected readonly notConfigured = computed(() => {
    const error = this.settings.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    return error && !this.notConfigured() ? problemMessage(error) : null;
  });

  protected readonly rules = linkedSignal(() =>
    toText(this.settings.hasValue() ? this.settings.value().titleRules : undefined),
  );
  protected readonly rulesForm = form(this.rules);
  readonly unsavedChanges = unsavedChanges(() =>
    this.settings.hasValue()
      ? titleRulesChanges(this.rules(), this.settings.value().titleRules)
      : 0,
  );
  protected readonly saveMessage = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);

  protected readonly audit = this.api.titleAudit();
  protected readonly auditError = computed(() => {
    const error = this.audit.error();
    return error ? problemMessage(error) : null;
  });
  /** The draft as it was when a field was last left; `undefined` while it is as saved. */
  private readonly previewed = signal<TitleRules | undefined>(undefined);
  protected readonly preview = this.api.titleRulesPreview(() => this.previewed());
  protected readonly previewError = computed(() => {
    const error = this.preview.error();
    return error ? problemMessage(error) : null;
  });
  protected readonly previewText = computed(() => {
    const counted = this.previewed();
    if (!counted || !sameRules(counted, toRules(this.rules())) || !this.preview.hasValue()) {
      return null;
    }
    const { returns, rejects } = this.preview.value();
    return (
      `Saving lets through ${titles(returns)} the saved words drop, and drops ${titles(rejects)} ` +
      'they let through. Dropped vacancies come back with the next collection; those let through stay.'
    );
  });

  protected countChange(): void {
    this.previewed.set(this.unsavedChanges() > 0 ? toRules(this.rules()) : undefined);
  }

  protected save(event: Event): void {
    event.preventDefault();
    if (!this.settings.hasValue()) {
      return;
    }
    const current = this.settings.value();
    submit(this.rulesForm, async () => {
      const text = this.rules();
      const settings: Settings = { ...current, titleRules: toRules(text) };
      this.saveMessage.set(null);
      try {
        this.settings.value.set(await this.api.saveSettings(settings));
        this.rulesForm().reset();
        this.previewed.set(undefined);
        this.audit.reload();
        this.saveMessage.set({ kind: 'ok', text: 'Saved. The next collection applies the words.' });
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.settings.reload();
          this.saveMessage.set({
            kind: 'error',
            text: 'The settings changed since you opened them. They are read again; make your change again.',
          });
          return;
        }
        this.saveMessage.set({ kind: 'error', text: problemMessage(error) });
      }
    });
  }
}

function sameRules(one: TitleRules, other: TitleRules): boolean {
  return (['pass', 'fail', 'overrides'] as const).every(
    (list) => one[list].join('\n') === other[list].join('\n'),
  );
}

function titles(count: number): string {
  return count === 1 ? '1 stored title' : `${count} stored titles`;
}
