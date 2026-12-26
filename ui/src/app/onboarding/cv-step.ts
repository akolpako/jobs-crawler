import { Component, computed, inject, input, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { fileSize } from '../shared/file-size';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { CvChoice, OnboardingAnswers } from './onboarding-answers';
import { adviceOn, adviceProvider, stagesOf } from './onboarding-ai';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';

/** What the browser checks before the server does: the extension and 5 MB. */
export const CV_MAX_BYTES = 5 * 1024 * 1024;
const CV_TYPES = /\.(pdf|docx)$/i;
/** The field of {@link OnboardingAnswers.refuse} that says why the file was not taken. */
export const CV_FIELD = 'cv';

/** Why the browser does not take `file`; empty when it does. */
export function cvProblem(file: File, words: { tooBig: string; wrongType: string }): string {
  if (!CV_TYPES.test(file.name)) return words.wrongType;
  return file.size > CV_MAX_BYTES ? words.tooBig : '';
}

/**
 * Page 9: Prepare and the CV. The two options keep their place; what an uploaded CV needs stands under both. The file
 * stays in the browser until the settings are written.
 */
@Component({
  selector: 'app-cv-step',
  imports: [LoadProblem, StepIcon, StepMore],
  template: `
    <header class="head">
      <app-step-icon [page]="9" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body">
      <div class="radios" role="radiogroup" [attr.aria-label]="t().onboarding.finish.rows.cv">
        @for (option of options(); track option.value) {
          <label class="tile radio">
            <input
              type="radio"
              name="ob-cv"
              [value]="option.value"
              [checked]="answers.cv() === option.value"
              (change)="answers.change(answers.cv, option.value)"
            />
            <b>{{ option.name }}</b>
            @if (option.what) {
              <span>{{ option.what }}</span>
            }
          </label>
        }
      </div>
      @if (answers.cv() === 'file') {
        @if (answers.cvFile(); as file) {
          <div class="drop has">
            <b>{{ file.name }} · {{ size(file) }}</b>
            <button type="button" class="btn" (click)="picker.click()">{{ w().pickOther }}</button>
          </div>
        } @else {
          <div
            class="drop"
            [class.over]="over()"
            (dragover)="dragOver($event)"
            (dragleave)="over.set(false)"
            (drop)="dropped($event)"
          >
            <span>{{ draftAgain() ? w().again : w().drop }}</span>
            <span class="note">{{ w().formats }}</span>
            <button type="button" class="btn" (click)="picker.click()">{{ w().pick }}</button>
          </div>
        }
        <input
          #picker
          class="sr"
          type="file"
          accept=".pdf,.docx"
          tabindex="-1"
          aria-hidden="true"
          (change)="picked(picker)"
        />
        @if (refused(); as why) {
          <p class="err" role="alert">{{ why }}</p>
        }
        @if (answers.cvFile()) {
          @if (prepare() === 'api') {
            <label class="switch">
              <input
                type="checkbox"
                role="switch"
                [checked]="advised()"
                (change)="advice($event)"
              />
              {{ w().advice }}
            </label>
            @if (recipient(); as provider) {
              <p class="note">{{ w().adviceWhat(provider) }}</p>
            }
          } @else if (prepare() === 'agent') {
            <p class="note">{{ w().agentLine }}</p>
          }
          @if (prepare() !== 'agent' && (models.error() || plan.error())) {
            <app-load-problem [text]="t().onboarding.finish.aiFailed" (retried)="reloadAi()" />
          }
        }
      }
    </div>
  `,
  styleUrls: ['./step.css', './switch.css'],
  styles: `
    .radios {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .radio {
      display: grid;
      grid-template-columns: auto 1fr;
      gap: 4px 12px;
      padding: 12px 16px;
    }
    .radio input {
      grid-row: span 2;
      align-self: start;
      width: 16px;
      height: 16px;
      margin: 4px 0 0;
      accent-color: var(--accent);
    }
    .radio span {
      color: var(--muted);
      font-size: var(--t-body);
    }
    .drop {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 4px;
      padding: 24px 20px;
      border: 1px dashed var(--edge);
      border-radius: var(--r-l);
      text-align: center;
      color: var(--muted);
    }
    .drop.over {
      border-color: var(--accent);
    }
    .drop .btn {
      margin-top: 8px;
    }
    .drop.has {
      border-style: solid;
      border-color: var(--line-strong);
      color: var(--text);
    }
    @media (max-width: 899px) {
      .drop .btn {
        min-height: 40px;
      }
    }
    .err {
      margin: 0;
      padding: 8px 12px;
      border-radius: var(--r-m);
      background: var(--red-soft);
      color: var(--red);
    }
  `,
})
export class CvStep {
  protected readonly answers = inject(OnboardingAnswers);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.cv);
  /** Opened from a draft: the file has to be chosen again. */
  readonly resumed = input(false);
  protected readonly over = signal(false);
  protected readonly draftAgain = computed(() => this.resumed() && !this.answers.cvFile());
  protected readonly refused = computed(() => this.answers.typed()[CV_FIELD] ?? '');
  protected readonly options = computed<{ value: CvChoice; name: string; what: string }[]>(() => [
    { value: 'file', name: this.w().upload, what: '' },
    { value: 'none', name: this.w().none, what: this.w().noneWhat },
  ]);

  private readonly api = inject(JobsApi);
  protected readonly plan = this.api.modelPlan(() => this.answers.chosenMode() !== 'agent');
  /** Who will do Prepare; `null` until the stored plan says. */
  protected readonly prepare = computed(() => {
    const stored = this.plan.hasValue() ? this.plan.value() : null;
    return stagesOf(this.answers.chosenMode(), stored)?.prepare ?? null;
  });
  protected readonly models = this.api.modelOptions(() => this.prepare() === 'api');
  protected readonly advised = computed(() =>
    this.plan.hasValue()
      ? adviceOn(this.plan.value(), this.answers.snapshot())
      : (this.answers.cvAdvice() ?? true),
  );
  /** The name of the provider the CV would go to with the advice on. */
  protected readonly recipient = computed(() => {
    if (!this.models.hasValue() || !this.plan.hasValue()) return null;
    const answers = this.answers.snapshot();
    return adviceProvider(this.models.value(), this.plan.value(), answers)?.name ?? null;
  });

  protected reloadAi(): void {
    this.models.reload();
    this.plan.reload();
  }

  protected size(file: File): string {
    return fileSize(this.t().cv, this.i18n.formats(), file.size);
  }

  protected picked(field: HTMLInputElement): void {
    const file = field.files?.[0];
    field.value = '';
    if (file) this.take(file);
  }

  protected dragOver(event: DragEvent): void {
    event.preventDefault();
    this.over.set(true);
  }

  protected dropped(event: DragEvent): void {
    event.preventDefault();
    this.over.set(false);
    const file = event.dataTransfer?.files[0];
    if (file) this.take(file);
  }

  protected advice(event: Event): void {
    this.answers.change(this.answers.cvAdvice, (event.target as HTMLInputElement).checked);
  }

  private take(file: File): void {
    const why = cvProblem(file, this.w());
    this.answers.refuse(CV_FIELD, why);
    this.answers.cvFile.set(why ? null : file);
    this.answers.changes.update((n) => n + 1);
  }
}
