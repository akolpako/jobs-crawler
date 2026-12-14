import { Component, computed, inject, input, output } from '@angular/core';
import { httpResource } from '@angular/common/http';
import { ModelKey } from '../api/model';
import { I18n } from '../i18n/i18n';
import { StageKey, StagePicture } from '../shared/stage-picture/stage-picture';
import { andList, countryName } from './country-presets';
import { keyWorks } from './evaluate-step';
import { OnboardingAnswers } from './onboarding-answers';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StepIcon } from './step-icon';

/** Why the write did not go through: the server's phrase and the page of its part, or settings that exist already. */
export type WriteRefusal =
  | { readonly kind: 'part'; readonly text: string; readonly page: number | null }
  | { readonly kind: 'conflict' };

const STAGES: readonly StageKey[] = ['collect', 'evaluate', 'review', 'prepare', 'applied'];

interface SummaryRow {
  readonly name: string;
  readonly value: string;
  readonly page: number;
}

/**
 * Page 10: the five stages, what will not work as chosen, and the summary of the answers with a way back to each
 * page. What will not work is a problem with the button that fixes it, and its row of the summary is left out. The
 * write itself is "Открыть приложение" in the foot; its refusal stands on top.
 */
@Component({
  selector: 'app-summary-step',
  imports: [LoadProblem, StagePicture, StepIcon],
  template: `
    <header class="head">
      <app-step-icon [page]="10" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    @if (!key.isLoading()) {
      <div class="body split">
        @if (refusal(); as refused) {
          @if (refused.kind === 'conflict') {
            <app-load-problem
              kind="warn"
              [label]="t().digest.attention"
              [text]="w().conflict"
              [fix]="w().openApp"
              (retried)="openApp.emit()"
            />
          } @else {
            <app-load-problem
              [text]="w().notSaved(refused.text)"
              [fix]="refused.page ? names()[refused.page - 1] : ''"
              (retried)="refused.page && goTo.emit(refused.page)"
            />
          }
        }
        @if (key.error()) {
          <app-load-problem [text]="w().keyFailed" (retried)="key.reload()" />
        }
        @if (lacks().length) {
          <div class="lacks">
            @for (lack of lacks(); track lack.page) {
              <app-load-problem
                kind="warn"
                quiet
                [label]="t().digest.attention"
                [text]="lack.text"
                [fix]="lack.fix"
                (retried)="goTo.emit(lack.page)"
              />
            }
          </div>
        }
        <ol class="stages">
          @for (stage of stages(); track stage.key) {
            <li>
              <span class="tile"><app-stage-picture [key]="stage.key" /></span>
              <span
                ><b>{{ t().pipeline.stages[stage.key] }}</b
                ><span class="cap">{{ stage.phrase }}</span></span
              >
            </li>
          }
        </ol>
        <ul class="sum aside">
          @for (row of rows(); track row.name) {
            <li>
              <span
                >{{ row.name }}: <span class="n">{{ row.value }}</span></span
              >
              <a
                href="/onboarding"
                [attr.aria-label]="w().changeOf(row.name)"
                (click)="go(row.page, $event)"
                >{{ w().change }}</a
              >
            </li>
          }
        </ul>
      </div>
    }
  `,
  styleUrls: ['./step.css'],
  styles: `
    .stages {
      display: flex;
      flex-direction: column;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .stages li {
      position: relative;
      display: flex;
      align-items: center;
      gap: 16px;
      padding: 8px 0;
    }
    .stages li:not(:last-child)::after {
      content: '';
      position: absolute;
      left: 28px;
      top: 64px;
      width: 1px;
      height: 16px;
      background: var(--line-strong);
    }
    .stages .tile {
      display: grid;
      place-items: center;
      flex: none;
      width: 56px;
      height: 56px;
      cursor: default;
    }
    .stages b {
      font-weight: 500;
    }
    .cap {
      display: block;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .sum {
      margin: 0;
      padding: 0;
      list-style: none;
      border-top: 1px solid var(--line);
    }
    .sum li {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0 12px;
      padding: 8px 0;
      border-bottom: 1px solid var(--line);
      font-size: var(--t-body);
    }
    .sum li > span {
      flex: 1;
    }
    .sum a {
      display: inline-flex;
      align-items: center;
      min-height: 32px;
    }
    .sum .n {
      font-variant-numeric: tabular-nums;
    }
    .lacks {
      display: flex;
      flex-direction: column;
    }
    @media (max-width: 899px) {
      .sum a {
        min-height: 44px;
      }
    }
  `,
})
export class SummaryStep {
  protected readonly answers = inject(OnboardingAnswers);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.finish);
  protected readonly names = computed(() => this.t().onboarding.names);

  readonly refusal = input<WriteRefusal | null>(null);
  /** A link to an earlier page. */
  readonly goTo = output<number>();
  /** The settings exist already: the app opens. */
  readonly openApp = output();

  private readonly builtin = computed(() => this.answers.mode() === 'builtin');
  /** The key is read only with the built-in evaluation, as on page 8. */
  protected readonly key = httpResource<ModelKey>(() =>
    this.builtin() ? '/api/model/key' : undefined,
  );
  private readonly hasKey = computed(() => this.key.hasValue() && keyWorks(this.key.value()));

  protected readonly stages = computed(() => {
    const p = this.w().phrases;
    return STAGES.map((key) => ({
      key,
      phrase: key === 'evaluate' ? (this.builtin() ? p.evaluateApp : p.evaluateAgent) : p[key],
    }));
  });

  protected readonly lacks = computed(() => {
    const w = this.w();
    const lacks: { text: string; fix: string; page: number }[] = [];
    if (!this.answers.sites().length) lacks.push({ text: w.lackSites, fix: w.fixSites, page: 7 });
    if (this.builtin() && this.key.hasValue() && !this.hasKey())
      lacks.push({ text: w.lackKey, fix: w.fixKey, page: 8 });
    return lacks;
  });

  protected readonly rows = computed<readonly SummaryRow[]>(() => {
    const w = this.w();
    const r = w.rows;
    const a = this.answers;
    const points = a.points();
    const sites = a.sites().length;
    const language = this.i18n.language();
    const countries = a.countries().map((code) => countryName(code, language));
    const rows: SummaryRow[] = [
      { name: r.countries, value: andList(countries, language), page: 2 },
      { name: r.keywords, value: String(a.keywords().length), page: 3 },
      { name: r.rules, value: String(a.rules().filter((x) => x.on).length), page: 5 },
      { name: r.plus, value: String(points.plus.filter((p) => p.on).length), page: 6 },
      { name: r.minus, value: String(points.minus.filter((p) => p.on).length), page: 6 },
    ];
    if (sites) rows.push({ name: r.sites, value: String(sites), page: 7 });
    rows.push({ name: r.who, value: this.builtin() ? w.whoApp : w.whoAgent, page: 8 });
    if (this.builtin() && this.hasKey()) rows.push({ name: r.key, value: w.yes, page: 8 });
    const cv = a.cv() === 'file' && !!a.cvFile();
    rows.push({ name: r.cv, value: cv ? w.chosen : w.no, page: 9 });
    return rows;
  });

  protected go(page: number, event: Event): void {
    event.preventDefault();
    this.goTo.emit(page);
  }
}
