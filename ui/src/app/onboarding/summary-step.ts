import { Component, computed, inject, input, output } from '@angular/core';
import { httpResource } from '@angular/common/http';
import { ModelKey } from '../api/model';
import { I18n } from '../i18n/i18n';
import { StageKey, StagePicture } from '../shared/stage-picture/stage-picture';
import { andList, countryName } from './country-presets';
import { keyWorks } from './evaluate-step';
import { OnboardingAnswers } from './onboarding-answers';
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
  readonly lack: string;
}

/**
 * Page 10: the five stages, what will not work as chosen, and the summary of the answers with a way back to each
 * page. The write itself is "Открыть приложение" in the foot; its refusal stands on top.
 */
@Component({
  selector: 'app-summary-step',
  imports: [StagePicture, StepIcon],
  template: `
    <header class="head">
      <app-step-icon [page]="10" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <div class="body split">
      @if (refusal(); as refused) {
        @if (refused.kind === 'conflict') {
          <p class="warn" role="alert">
            {{ w().conflict }} <a href="/digest" (click)="open($event)">{{ w().openApp }}</a>
          </p>
        } @else {
          <p class="err" role="alert">
            {{ w().notSaved(refused.text) }}
            @if (refused.page; as page) {
              <a href="/onboarding" (click)="go(page, $event)">{{ names()[page - 1] }}</a>
            }
          </p>
        }
      }
      @for (lack of lacks(); track lack.page) {
        <p class="warn">
          {{ lack.text }}
          <a href="/onboarding" (click)="go(lack.page, $event)">{{ names()[lack.page - 1] }}</a>
        </p>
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
            @if (row.lack) {
              <b class="lack">{{ row.lack }}</b>
            }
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
    .lack {
      order: 3;
      flex-basis: 100%;
      color: var(--minus);
      font-weight: 400;
    }
    .err {
      margin: 0;
      padding: 8px 12px;
      border-radius: var(--r-m);
      background: var(--red-soft);
      color: var(--red);
    }
    .err a,
    .warn a {
      color: inherit;
      text-decoration: underline;
      text-underline-offset: 3px;
    }
    @media (max-width: 640px) {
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
  private readonly key = httpResource<ModelKey>(() =>
    this.builtin() ? '/api/model/key' : undefined,
  );
  private readonly hasKey = computed(() => keyWorks(this.key.value()));

  protected readonly stages = computed(() => {
    const p = this.w().phrases;
    return STAGES.map((key) => ({
      key,
      phrase: key === 'evaluate' ? (this.builtin() ? p.evaluateApp : p.evaluateAgent) : p[key],
    }));
  });

  protected readonly lacks = computed(() => {
    const w = this.w();
    const lacks: { text: string; page: number }[] = [];
    if (!this.answers.sites().length) lacks.push({ text: w.lackSites, page: 7 });
    if (this.builtin() && !this.hasKey()) lacks.push({ text: w.lackKey, page: 8 });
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
      { name: r.countries, value: andList(countries, language), page: 2, lack: '' },
      { name: r.keywords, value: String(a.keywords().length), page: 3, lack: '' },
      { name: r.rules, value: String(a.rules().filter((x) => x.on).length), page: 5, lack: '' },
      { name: r.plus, value: String(points.plus.filter((p) => p.on).length), page: 6, lack: '' },
      { name: r.minus, value: String(points.minus.filter((p) => p.on).length), page: 6, lack: '' },
      { name: r.sites, value: String(sites), page: 7, lack: sites ? '' : w.rowNoSites },
      { name: r.who, value: this.builtin() ? w.whoApp : w.whoAgent, page: 8, lack: '' },
    ];
    if (this.builtin()) {
      const key = this.hasKey();
      rows.push({ name: r.key, value: key ? w.yes : w.no, page: 8, lack: key ? '' : w.rowNoKey });
    }
    const cv = a.cv() === 'file' && !!a.cvFile();
    rows.push({ name: r.cv, value: cv ? w.chosen : w.no, page: 9, lack: '' });
    return rows;
  });

  protected go(page: number, event: Event): void {
    event.preventDefault();
    this.goTo.emit(page);
  }

  protected open(event: Event): void {
    event.preventDefault();
    this.openApp.emit();
  }
}
