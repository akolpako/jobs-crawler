import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, submit } from '@angular/forms/signals';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { Settings, TitleRules } from '../api/settings';
import { TitleAudit } from './title-audit/title-audit';
import { SaveBar } from '../shared/save-bar/save-bar';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { problemMessage } from '../api/problem';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';
import { SaveConflict } from '../shared/save-conflict/save-conflict';
import { focusWhenRendered } from '../shared/focus';
import { rebaseWords } from './rebase';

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

/** `mine`, typed against `was`, put on top of `now`: a list the user left alone takes the stored words. */
export function rebaseRules(
  was: TitleRules,
  mine: TitleRulesText,
  now: TitleRules,
): TitleRulesText {
  const list = (key: keyof TitleRules): string => {
    const words = toWords(mine[key]);
    if (words.join('\n') === was[key].join('\n')) return now[key].join('\n');
    if (now[key].join('\n') === was[key].join('\n')) return mine[key];
    return rebaseWords(was[key], words, now[key]).join('\n');
  };
  return { pass: list('pass'), fail: list('fail'), overrides: list('overrides') };
}

/**
 * The title filter words and their audit on the stored titles. Saving does not re-check stored vacancies: the next
 * collection applies the words to `title_rejected` again. Before a save the page counts what the draft would change,
 * once a field is left, so typing sends no requests.
 */
@Component({
  selector: 'app-title-rules-page',
  imports: [FormField, TitleAudit, SaveBar, LoadProblem, SaveConflict],
  templateUrl: './title-rules-page.html',
  styles: `
    .savebar {
      margin: 24px -28px 0;
    }
    @media (max-width: 899px) {
      .savebar {
        margin: 24px -16px 0;
      }
    }
  `,
})
export class TitleRulesPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly injector = inject(Injector);
  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly note = viewChild<ElementRef<HTMLElement>>('note');
  protected readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.titleRules);

  protected readonly settings = this.api.settings();
  protected readonly notConfigured = computed(() => {
    const error = this.settings.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    return error && !this.notConfigured() ? problemMessage(error, this.t().problem) : null;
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
  /** The server's words of a save refused as stale; `null` once the stored version is read again. */
  protected readonly conflict = signal<string | null>(null);

  protected readonly audit = this.api.titleAudit();
  protected readonly auditError = computed(() => {
    const error = this.audit.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  /** The draft as it was when a field was last left; `undefined` while it is as saved. */
  private readonly previewed = signal<TitleRules | undefined>(undefined);
  protected readonly preview = this.api.titleRulesPreview(() => this.previewed());
  protected readonly previewError = computed(() => {
    const error = this.preview.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly previewText = computed(() => {
    const counted = this.previewed();
    if (!counted || !sameRules(counted, toRules(this.rules())) || !this.preview.hasValue()) {
      return null;
    }
    const { returns, rejects } = this.preview.value();
    return this.w().preview(returns, rejects);
  });

  protected countChange(): void {
    this.previewed.set(this.unsavedChanges() > 0 ? toRules(this.rules()) : undefined);
  }

  protected saveNow(): void {
    this.save(new Event('submit'));
  }

  /** Back to the saved words; after a refused save those are read again. */
  protected discard(): void {
    this.rules.set(toText(this.settings.hasValue() ? this.settings.value().titleRules : undefined));
    this.rulesForm().reset();
    this.previewed.set(undefined);
    this.saveMessage.set(null);
    if (this.conflict() !== null) {
      this.conflict.set(null);
      this.settings.reload();
    }
    focusWhenRendered(this.injector, () => this.heading()?.nativeElement ?? null);
  }

  /** Reads the stored settings and puts the user's unsaved words back on top. */
  protected async reloadKeeping(): Promise<void> {
    if (!this.settings.hasValue()) return;
    let stored: Settings;
    try {
      stored = await this.api.readSettings();
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    const rules = rebaseRules(this.settings.value().titleRules, this.rules(), stored.titleRules);
    this.settings.value.set(stored);
    this.rules.set(rules);
    this.conflict.set(null);
    this.countChange();
    this.audit.reload();
    const words = this.t().settings;
    this.say('ok', this.unsavedChanges() > 0 ? words.rebased : words.alreadyStored);
  }

  private say(kind: 'ok' | 'error', text: string): void {
    this.saveMessage.set({ kind, text });
    focusWhenRendered(this.injector, () => this.note()?.nativeElement ?? null);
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
      this.conflict.set(null);
      try {
        this.settings.value.set(await this.api.saveSettings(settings));
        this.rulesForm().reset();
        this.previewed.set(undefined);
        this.audit.reload();
        this.say('ok', this.w().saved);
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.conflict.set(problemMessage(error, this.t().problem));
          return;
        }
        this.say('error', problemMessage(error, this.t().problem));
      }
    });
  }
}

function sameRules(one: TitleRules, other: TitleRules): boolean {
  return (['pass', 'fail', 'overrides'] as const).every(
    (list) => one[list].join('\n') === other[list].join('\n'),
  );
}
