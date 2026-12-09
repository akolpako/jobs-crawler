import { Component, computed, inject } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { union } from './country-presets';
import { OnboardingAnswers } from './onboarding-answers';
import { StepIcon } from './step-icon';
import { starInside, titleParts, verdict } from './title-match';
import { WordGroup, WordList } from './word-list';
import {
  EXAMPLE_TITLES,
  FAIL_LEVEL_WORDS,
  FAIL_OTHER_WORDS,
  holds,
  norm,
  PASS_WORDS,
  without,
} from './words';

/**
 * Page 4: the title filter. The required words start from the search words of page 3, all chosen; the stop words are
 * optional. The example counts three invented titles against both lists on every change and rewrites only its texts.
 */
@Component({
  selector: 'app-title-filter-step',
  imports: [StepIcon, WordList],
  template: `
    <header class="head">
      <app-step-icon [page]="4" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().leadStart }}<code>*</code>{{ w().leadEnd }}</p>
    <div class="body split">
      <section class="list need" aria-labelledby="h-pass">
        <div class="list-h">
          <h2 id="h-pass">{{ w().need }}</h2>
          <p>{{ w().needText }}</p>
        </div>
        <app-word-list
          name="add-pass"
          [groups]="passGroups()"
          [chosen]="answers.pass()"
          [own]="answers.ownPass()"
          [warned]="answers.both()"
          [check]="check"
          (toggled)="togglePass($event)"
          (added)="addPass($event)"
          (removed)="removePass($event)"
          (refused)="answers.refuse('pass', $event)"
        />
      </section>
      <section class="try aside" aria-labelledby="h-try" aria-live="polite">
        <h2 id="h-try">{{ w().tryTitle }}</h2>
        <ul>
          @for (row of rows(); track row.title) {
            <li [class.kept]="row.kept">
              <span class="ttl">
                @for (part of row.parts; track $index) {
                  @if (part.mark) {
                    <mark [class]="part.mark">{{ part.text }}</mark>
                  } @else {
                    {{ part.text }}
                  }
                }
              </span>
              <span class="why">{{ row.why }}</span>
            </li>
          }
        </ul>
        <p class="clash" [class.on]="answers.both().length > 0">{{ clash() }}</p>
      </section>
      <section class="list stop" aria-labelledby="h-fail">
        <div class="list-h">
          <h2 id="h-fail">{{ w().stop }}</h2>
          <span class="opt">{{ w().optional }}</span>
          <p>{{ w().stopText }}</p>
        </div>
        <app-word-list
          name="add-fail"
          [groups]="failGroups()"
          [chosen]="answers.fail()"
          [own]="answers.ownFail()"
          [warned]="answers.both()"
          [check]="check"
          (toggled)="toggleFail($event)"
          (added)="addFail($event)"
          (removed)="removeFail($event)"
          (refused)="answers.refuse('fail', $event)"
        />
        <p class="note">{{ w().whole }}</p>
      </section>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .lead code {
      font-family: var(--font-num);
      font-size: 0.875em;
    }
    .list {
      display: flex;
      flex-direction: column;
      gap: 12px;
    }
    .list.stop {
      padding-top: 24px;
      border-top: 1px solid var(--line);
    }
    .list-h {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 12px;
    }
    .list-h h2 {
      margin: 0;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .list-h p {
      flex-basis: 100%;
      margin: 0;
      color: var(--muted);
    }
    .need h2 {
      color: var(--plus);
    }
    .stop h2 {
      color: var(--red);
    }
    .opt {
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .try {
      padding: 12px 16px;
      border-radius: var(--r-l);
      background: var(--panel-2);
    }
    .try h2 {
      margin: 0;
      padding-bottom: 4px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .try ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .try li {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      align-items: baseline;
      gap: 4px 16px;
      padding: 8px 0;
      border-top: 1px solid var(--line);
    }
    .try li:first-child {
      border-top: 0;
    }
    .ttl {
      color: var(--muted);
      font-weight: 500;
    }
    .kept .ttl {
      color: var(--text);
    }
    mark {
      --tint: transparent;
      padding: 1px 0;
      border-radius: 1px;
      background: var(--tint);
      box-shadow:
        -3px 0 0 var(--tint),
        3px 0 0 var(--tint);
      color: inherit;
      font-weight: 500;
    }
    mark.yes {
      --tint: var(--plus-soft);
      color: var(--plus);
    }
    mark.no {
      --tint: var(--red-soft);
      color: var(--red);
    }
    .why {
      min-height: 2lh;
      color: var(--red);
      font-size: var(--t-meta);
    }
    .kept .why {
      color: var(--plus);
    }
    .clash {
      min-height: calc(2lh + 8px);
      margin: 0;
      padding-top: 8px;
      border-top: 1px solid var(--line);
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .clash.on {
      color: var(--minus);
    }
    @media (min-width: 641px) and (max-width: 1279px) {
      .try li {
        grid-template-columns: minmax(0, 2fr) minmax(0, 3fr);
      }
      .why {
        min-height: 0;
        text-align: right;
      }
      .clash {
        min-height: 0;
      }
    }
  `,
})
export class TitleFilterStep {
  private readonly t = inject(I18n).t;
  protected readonly answers = inject(OnboardingAnswers);
  protected readonly w = computed(() => this.t().onboarding.titleFilter);

  protected readonly passGroups = computed<WordGroup[]>(() => {
    const from = this.answers.fromSearch();
    const all = union([PASS_WORDS, this.answers.merged().passWords]);
    const more = { label: this.w().more, words: all.filter((w) => !from.includes(norm(w))) };
    return from.length ? [{ label: this.w().fromSearch, words: from }, more] : [more];
  });
  protected readonly failGroups = computed<WordGroup[]>(() => [
    {
      label: this.w().level,
      words: union([FAIL_LEVEL_WORDS, this.answers.merged().levelFailWords]),
    },
    { label: this.w().other, words: FAIL_OTHER_WORDS },
  ]);
  protected readonly rows = computed(() => {
    const w = this.w();
    return EXAMPLE_TITLES.map((title) => {
      const v = verdict(title, this.answers.pass(), this.answers.fail());
      const why = v.stop
        ? w.cut(v.stop.word, v.need?.word ?? null)
        : v.need
          ? w.kept(v.need.word)
          : w.none;
      return { title, kept: !v.stop && !!v.need, parts: titleParts(v), why };
    });
  });
  protected readonly clash = computed(() => {
    const both = this.answers.both();
    return both.length ? this.w().both(both[0]) : this.w().wins;
  });
  protected readonly check = (word: string) => (starInside(word) ? this.w().star : '');

  protected togglePass(word: string): void {
    const key = norm(word);
    if (this.answers.fromSearch().includes(key)) {
      const off = this.answers.passOff();
      this.answers.change(
        this.answers.passOff,
        off.includes(key) ? without(off, key) : [...off, key],
      );
      return;
    }
    const picked = this.answers.passPicked();
    this.answers.change(
      this.answers.passPicked,
      picked.includes(key) ? without(picked, key) : [...picked, key],
    );
  }

  protected addPass(word: string): void {
    const key = norm(word);
    this.answers.change(this.answers.passPicked, [...this.answers.passPicked(), key]);
    this.answers.change(this.answers.ownPass, [...this.answers.ownPass(), key]);
  }

  protected removePass(word: string): void {
    this.answers.change(this.answers.passPicked, without(this.answers.passPicked(), word));
    this.answers.change(this.answers.ownPass, without(this.answers.ownPass(), word));
  }

  protected toggleFail(word: string): void {
    const fail = this.answers.fail();
    this.answers.change(
      this.answers.fail,
      holds(fail, word) ? without(fail, word) : [...fail, norm(word)],
    );
  }

  protected addFail(word: string): void {
    this.answers.change(this.answers.fail, [...this.answers.fail(), norm(word)]);
    this.answers.change(this.answers.ownFail, [...this.answers.ownFail(), norm(word)]);
  }

  protected removeFail(word: string): void {
    this.answers.change(this.answers.fail, without(this.answers.fail(), word));
    this.answers.change(this.answers.ownFail, without(this.answers.ownFail(), word));
  }
}
