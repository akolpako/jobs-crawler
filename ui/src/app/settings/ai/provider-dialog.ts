import {
  Component,
  computed,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField } from '@angular/forms/signals';
import { HttpErrorResponse } from '@angular/common/http';
import { JobsApi } from '../../api/jobs-api';
import { AiTask, ProviderKind, ProviderOption } from '../../api/model';
import { problemMessage, problemProperty } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { WriteControl } from '../../shared/writes';
import { modal } from './modal';
import { TASKS } from './plan-draft';

/** Where a provider gives out its keys. */
const CONSOLES: Readonly<Record<ProviderKind, { readonly name: string; readonly url: string }>> = {
  anthropic: { name: 'console.anthropic.com', url: 'https://console.anthropic.com/settings/keys' },
  openai: { name: 'platform.openai.com', url: 'https://platform.openai.com/api-keys' },
  gemini: { name: 'aistudio.google.com', url: 'https://aistudio.google.com/apikey' },
};

interface Result {
  readonly bad: boolean;
  readonly text: string;
}

/**
 * The key of an AI provider: enter or replace it, check it, delete it. The key goes to the server and is never shown
 * again. The dialog closes itself on nothing: the page takes it away after `stored`, `deleted` or `closed`.
 */
@Component({
  selector: 'app-provider-dialog',
  imports: [FormField, WriteControl],
  template: `
    <!-- eslint-disable-next-line @angular-eslint/template/interactive-supports-focus -- Esc comes from the focused control inside -->
    <dialog
      #dialog
      aria-modal="true"
      aria-labelledby="provider-title"
      (cancel)="close($event)"
      (keydown.escape)="close($event)"
    >
      <form (submit)="save($event)" novalidate>
        <h2 id="provider-title">{{ title() }}</h2>
        <label class="key">
          <span class="field-label">{{ hasKey() ? key().newField : key().field }}</span>
          <input
            #field
            class="field"
            type="password"
            autocomplete="off"
            spellcheck="false"
            aria-describedby="provider-hint provider-result"
            [formField]="keyForm.key"
          />
        </label>
        <p class="fine" id="provider-hint">
          {{ w().createAt }}
          <a [href]="console().url" target="_blank" rel="noopener noreferrer">{{
            console().name
          }}</a>. {{ w().stays }}
          @if (provider().provider === 'gemini') {
            {{ w().freeTier }}
          }
        </p>
        <p class="res" id="provider-result" role="status" [class.bad]="shown()?.bad">
          {{ shown()?.text }}
        </p>
        <div class="foot">
          @if (hasKey()) {
            <button type="button" class="btn del" [appWrite]="busy()" (click)="remove()">
              {{ asked() ? w().deleteAnyway : w().delete }}
            </button>
            @if (canCheck()) {
              <button type="button" class="btn" [appWrite]="busy()" (click)="check()">
                {{ key().check }}
              </button>
            }
          }
          <button type="button" class="btn" [appWrite]="busy()" (click)="closed.emit()">
            {{ key().cancel }}
          </button>
          <button type="submit" class="btn primary" [appWrite]="busy()">{{ key().save }}</button>
        </div>
      </form>
    </dialog>
  `,
  styleUrl: './dialog.css',
  styles: `
    .key {
      display: grid;
      gap: 4px;
      margin-top: 14px;
    }
    .key .field {
      width: 100%;
      min-height: 34px;
    }
    .del {
      margin-right: auto;
      color: var(--red);
    }
    @media (max-width: 899.98px) {
      .key .field {
        min-height: 40px;
      }
    }
  `,
})
export class ProviderDialog {
  private readonly api = inject(JobsApi);
  protected readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.aiPlan.dialog);
  protected readonly key = computed(() => this.t().settings.ai.key);

  readonly provider = input.required<ProviderOption>();
  /** The tasks that lose their model when the provider goes, as stored or as chosen on the page. */
  readonly users = input<readonly AiTask[]>([]);

  readonly closed = output<void>();
  /** A new key is stored: accepted, or unchecked when the provider did not answer. */
  readonly stored = output<ProviderOption>();
  /** The stored key was asked about again; the provider as it is now, or `null` when it has to be read. */
  readonly checked = output<ProviderOption | null>();
  readonly deleted = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly field = viewChild.required<ElementRef<HTMLInputElement>>('field');

  protected readonly keyForm = form(signal({ key: '' }));
  protected readonly busy = signal(false);
  protected readonly asked = signal(false);
  private readonly result = signal<Result | null>(null);

  protected readonly hasKey = computed(() => this.provider().state !== 'missing');
  protected readonly canCheck = computed(
    () => this.provider().state !== 'unreadable' && this.keyForm.key().value() === '',
  );
  protected readonly title = computed(() =>
    this.hasKey() ? this.provider().name : this.w().title(this.provider().name),
  );
  protected readonly console = computed(() => CONSOLES[this.provider().provider]);
  /** What the last button answered; before it, what is wrong with the stored key. */
  protected readonly shown = computed<Result | null>(() => this.result() ?? this.trouble());

  private readonly trouble = computed<Result | null>(() => {
    const { state, name, hint } = this.provider();
    if (state === 'rejected') return { bad: true, text: this.w().rejected(name) };
    if (state === 'unchecked') return { bad: false, text: this.w().unreachable(name) };
    if (state !== 'unreadable') return null;
    return { bad: true, text: this.t().settings.aiPlan.unreadable(hint ?? '') };
  });

  constructor() {
    modal(this.dialog);
  }

  protected close(event: Event): void {
    event.preventDefault();
    if (!this.busy()) this.closed.emit();
  }

  protected async save(event: Event): Promise<void> {
    event.preventDefault();
    if (this.busy()) return;
    const key = this.keyForm.key().value().trim();
    if (key === '') {
      this.focusField();
      return;
    }
    await this.run(this.w().saving, async () => {
      try {
        this.stored.emit(await this.api.saveProviderKey(this.provider().provider, key));
      } catch (error) {
        const reason = problemMessage(error, this.t().problem);
        this.result.set({ bad: true, text: this.sentences(reason, this.w().nothingSaved) });
        this.focusField();
      }
    });
  }

  protected check(): Promise<void> {
    return this.run(this.key().checking, async () => {
      try {
        const provider = await this.api.checkProvider(this.provider().provider);
        this.result.set({ bad: false, text: this.w().accepted });
        this.checked.emit(provider);
      } catch (error) {
        this.result.set({ bad: true, text: this.checkFailed(error) });
        this.checked.emit(null);
      }
    });
  }

  /** A 503 of the check is the silence of the provider, not a fault of this server. */
  private checkFailed(error: unknown): string {
    return problemProperty(error, 'status') === 503
      ? this.w().notAnswered(this.provider().name)
      : problemMessage(error, this.t().problem);
  }

  /** The first press names the tasks left without a model, the second one deletes. */
  protected async remove(): Promise<void> {
    if (!this.asked() && this.users().length > 0) {
      this.ask(this.users());
      return;
    }
    await this.run('', async () => {
      try {
        await this.api.deleteProvider(this.provider().provider, this.asked());
        this.deleted.emit();
      } catch (error) {
        this.refusedDelete(error);
      }
    });
  }

  private refusedDelete(error: unknown): void {
    const named = problemProperty(error, 'tasks');
    if (error instanceof HttpErrorResponse && error.status === 409 && Array.isArray(named)) {
      this.ask(TASKS.filter((task) => named.includes(task)));
      return;
    }
    this.result.set({ bad: true, text: problemMessage(error, this.t().problem) });
  }

  private ask(tasks: readonly AiTask[]): void {
    const names = this.t().settings.aiPlan.tasks;
    this.asked.set(true);
    const list = tasks.map((task) => names[task]).join(', ');
    this.result.set({ bad: true, text: `${this.w().withoutModel(list)}.` });
  }

  private async run(progress: string, action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.result.set({ bad: false, text: progress });
    try {
      await action();
    } finally {
      this.busy.set(false);
    }
  }

  private sentences(first: string, second: string): string {
    return `${/[.!?]$/.test(first) ? first : `${first}.`} ${second}`;
  }

  private focusField(): void {
    this.field().nativeElement.focus();
  }
}
