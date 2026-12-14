import { Component, computed, inject, input, output } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { Language, LANGUAGES, OWN_NAMES } from '../i18n/language';
import { ArchiveImport, Imported } from '../settings/archive-import/archive-import';
import { Spider, SpiderPose } from '../shared/spider/spider';
import { GreetingWord } from './greeting';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';

/**
 * Page 1: the greeting, the language and the import of a configuration. A pick of a language redraws Onboarding at
 * once and writes nothing; the language goes to the server with the rest on the last page.
 */
@Component({
  selector: 'app-language-step',
  imports: [ArchiveImport, GreetingWord, Spider, StepIcon, StepMore],
  template: `
    <app-spider
      class="spider"
      [pose]="spiderPose()"
      [thread]="phone() ? 30 : 150"
      [motion]="motion()"
      (done)="spiderDone.emit($event)"
    />
    <app-step-icon class="icon" [page]="1" />
    <h1 id="ob-h" tabindex="-1">
      <span class="sr">{{ w().welcome }}</span>
      <app-greeting aria-hidden="true" [language]="language()" [still]="still()" />
    </h1>
    <p class="sub">{{ w().choose }}</p>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body split">
      @if (vacancies() > 0) {
        <p class="warn">{{ w().data(vacancies()) }}</p>
      }
      <div class="langs" role="radiogroup" [attr.aria-label]="w().choose">
        @for (option of options(); track option.code) {
          <label class="tile lang">
            <input
              class="sr"
              type="radio"
              name="language"
              [value]="option.code"
              [checked]="language() === option.code"
              (change)="picked.emit(option.code)"
            />
            <b [attr.lang]="option.code">{{ option.own }}</b>
            <span class="here">{{ option.here }}</span>
          </label>
        }
      </div>
      <section class="card aside" id="import" aria-labelledby="import-head">
        <h2 id="import-head">{{ w().has }}</h2>
        <p>{{ w().hasText }}</p>
        <app-archive-import
          class="flat"
          [chooseLabel]="w().file"
          [chooseHint]="w().fileHint"
          (imported)="imported.emit($event)"
        />
      </section>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    :host {
      position: relative;
    }
    .spider {
      position: absolute;
      top: -64px;
      right: 0;
      width: 64px;
      z-index: 2;
    }
    .icon {
      width: 40px;
      height: 40px;
      margin: 0 0 16px;
    }
    .sub {
      margin: 8px 0 0;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .sub + .lead {
      margin-top: 8px;
    }
    .langs {
      display: grid;
      grid-template-columns: repeat(3, minmax(0, 1fr));
      gap: 8px;
    }
    .lang {
      flex-direction: column;
      gap: 4px;
      padding: 12px 16px;
    }
    .here {
      min-height: 18px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .card {
      padding: 16px;
      border-radius: var(--r-l);
      background: var(--panel-2);
    }
    .card h2 {
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    .card p {
      margin: 4px 0 12px;
      color: var(--muted);
      font-size: var(--t-body);
    }
    @media (max-width: 640px) {
      .spider {
        top: -40px;
        width: 48px;
      }
      .langs {
        grid-template-columns: minmax(0, 1fr);
      }
      .lang {
        flex-direction: row;
        align-items: baseline;
        gap: 8px;
      }
    }
  `,
})
export class LanguageStep {
  private readonly i18n = inject(I18n);
  protected readonly w = computed(() => this.i18n.t().onboarding.language);
  protected readonly language = this.i18n.language;

  /** The vacancies the database holds already; a line says they stay. */
  readonly vacancies = input(0);
  /** The greeting stands still: no motion, or it was seen or a language was picked. */
  readonly still = input(false);
  readonly motion = input(true);
  readonly phone = input(false);
  readonly spiderPose = input<SpiderPose>('idle');

  readonly picked = output<Language>();
  readonly imported = output<Imported>();
  readonly spiderDone = output<SpiderPose>();

  protected readonly options = computed(() => {
    const formats = this.i18n.formats();
    return LANGUAGES.map((code) => {
      const here = formats.languageName(code);
      return { code, own: OWN_NAMES[code], here: here === OWN_NAMES[code] ? '' : here };
    });
  });
}
