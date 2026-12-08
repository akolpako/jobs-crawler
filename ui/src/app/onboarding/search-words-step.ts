import { Component, computed, inject } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { OnboardingAnswers } from './onboarding-answers';
import { StepIcon } from './step-icon';
import { WordGroup, WordList } from './word-list';
import {
  holds,
  LOCAL_WORDS,
  MANY_KEYWORDS,
  MAX_WORD,
  ROLE_WORDS,
  TECH_WORDS,
  without,
} from './words';

/**
 * Page 3: the search words, one list for every site. The count of searches stands under them from the start and
 * only its numbers change; from eight words it warns, without blocking.
 */
@Component({
  selector: 'app-search-words-step',
  imports: [StepIcon, WordList],
  template: `
    <header class="head">
      <app-step-icon [page]="3" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <div class="body split">
      <app-word-list
        name="add-keywords"
        [groups]="groups()"
        [chosen]="answers.keywords()"
        [own]="answers.ownKeywords()"
        [check]="check"
        (toggled)="toggle($event)"
        (added)="add($event)"
        (removed)="remove($event)"
        (refused)="answers.refuse('keywords', $event)"
      />
      <p class="count aside" [class.much]="much()" role="status">
        <span
          >{{ w().chosen }}<b class="n">{{ chosen() }}</b></span
        >
        <span
          >{{ perCollection() }}<b class="n wide">{{ searches() }}</b></span
        >
        <span class="many">{{ w().many }}</span>
      </p>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .count {
      display: flex;
      flex-direction: column;
      margin: 0;
      border-top: 1px solid var(--line);
      color: var(--muted);
      font-size: var(--t-body);
    }
    .count span {
      display: flex;
      justify-content: space-between;
      align-items: baseline;
      gap: 16px;
      padding: 8px 0;
      border-bottom: 1px solid var(--line);
    }
    .n {
      display: inline-block;
      min-width: 2ch;
      color: var(--text);
      font: 500 var(--t-head) / 1.5 var(--font-num);
      font-variant-numeric: tabular-nums;
      text-align: right;
    }
    .n.wide {
      min-width: 3ch;
    }
    .count .many {
      visibility: hidden;
      border-bottom: 0;
      color: var(--minus);
      font-size: var(--t-meta);
    }
    .count.much .n,
    .count.much .many {
      visibility: visible;
      color: var(--minus);
    }
  `,
})
export class SearchWordsStep {
  private readonly t = inject(I18n).t;
  protected readonly answers = inject(OnboardingAnswers);
  private readonly sources = inject(JobsApi).sources();
  protected readonly w = computed(() => this.t().onboarding.search);

  protected readonly groups = computed<WordGroup[]>(() => [
    { label: this.w().role, words: ROLE_WORDS },
    { label: this.w().tech, words: TECH_WORDS },
    { label: this.w().local, words: LOCAL_WORDS },
  ]);
  protected readonly chosen = computed(() => this.answers.keywords().length);
  /** The sites a collection searches; `null` while unknown, and then the count is per site. */
  private readonly sites = computed(() =>
    !this.sources.error() && this.sources.hasValue()
      ? this.sources.value().filter((s) => s.adapter).length
      : null,
  );
  protected readonly perCollection = computed(() => {
    const sites = this.sites();
    return sites ? this.w().onSites(sites) : this.w().onEachSite;
  });
  protected readonly searches = computed(() => this.chosen() * (this.sites() || 1));
  protected readonly much = computed(() => this.chosen() >= MANY_KEYWORDS);
  protected readonly check = (word: string) =>
    word.length > MAX_WORD ? this.w().tooLong(word.length) : '';

  protected toggle(word: string): void {
    const keywords = this.answers.keywords();
    if (holds(keywords, word)) {
      this.answers.change(this.answers.keywords, without(keywords, word));
      return;
    }
    this.joinRequired(word);
    this.answers.change(this.answers.keywords, [...keywords, word]);
  }

  protected add(word: string): void {
    this.joinRequired(word);
    this.answers.change(this.answers.keywords, [...this.answers.keywords(), word]);
    this.answers.change(this.answers.ownKeywords, [...this.answers.ownKeywords(), word]);
  }

  /** A search word chosen again joins the required words of page 4 chosen, even if it was taken out there. */
  private joinRequired(word: string): void {
    const off = this.answers.passOff();
    if (holds(off, word)) this.answers.change(this.answers.passOff, without(off, word));
  }

  protected remove(word: string): void {
    this.answers.change(this.answers.keywords, without(this.answers.keywords(), word));
    this.answers.change(this.answers.ownKeywords, without(this.answers.ownKeywords(), word));
  }
}
