import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { RuleProposal } from '../../api/proposal';
import { I18n } from '../../i18n/i18n';
import { focusWhenRendered } from '../../shared/focus';
import { Pill } from '../../shared/pill/pill';
import { More } from '../../shared/more/more';
import { Tip } from '../../shared/tip/tip';
import { SaveConflict } from '../../shared/save-conflict/save-conflict';
import { firstSentence } from '../../prepare/cv/cv-text';
import { ProposalChange } from '../proposal-change/proposal-change';
import { WriteControl } from '../../shared/writes';
import {
  answeredWhere,
  evidenceUnit,
  headline,
  isTitleChange,
  sourceWords,
} from '../proposal-words';

/** What Accept does, as facts of the card: what it saves and how many vacancies are evaluated again. */
export interface AcceptFacts {
  /** Such as `the title filter` or `criteria version 8`. */
  readonly saves: string;
  /** `null` when nothing is evaluated again or the count is not read yet. */
  readonly again: number | null;
}

interface Fact {
  readonly name: string;
  readonly value: string;
  /** The bubble of the value; none when `null`. */
  readonly tip: string | null;
}

/** The line an answer given on this page leaves on its card until the page or the filter changes. */
export interface ProposalNote {
  readonly kind: 'ok' | 'error';
  readonly text: string;
}

/**
 * One proposal, flat as a stage pane: the headline with Reject… and Accept beside it, the words that change, the first
 * sentence of the evidence and up to three facts (the evidence count, what Accept saves and evaluates again, an earlier
 * rejection). More holds what they do not say. An answered card says the answer first.
 */
@Component({
  selector: 'app-proposal-card',
  imports: [Pill, ProposalChange, More, Tip, SaveConflict, WriteControl],
  template: `
    <section class="card" [class.answered-now]="note() !== null" [attr.aria-label]="title()">
      <div class="head">
        <div class="ph">
          <h3 #heading tabindex="-1">{{ title() }}</h3>
          <small>{{ from() }} · {{ created() }}</small>
        </div>
        @if (proposal().status === 'pending' && !rejecting()) {
          <span class="acts">
            <button
              #rejectButton
              type="button"
              class="btn"
              [appWrite]="busy()"
              (click)="openReject()"
            >
              {{ w().rejectGo }}
            </button>
            <button type="button" class="btn primary" [appWrite]="busy()" (click)="accepted.emit()">
              {{ w().accept }}
            </button>
          </span>
        }
      </div>
      <div class="body">
        @switch (proposal().status) {
          @case ('pending') {}
          @case ('outdated') {
            <p class="answered">
              <app-pill [text]="w().outdated" /><span class="what">{{ decided() }}</span>
            </p>
          }
          @case ('rejected') {
            <p class="answered">
              <app-pill [text]="w().rejected" tone="red" /><span class="what"
                >{{ w().rejectedWhere(where(proposal()), decided()) }}
                <q class="said">{{ proposal().reason }}</q></span
              >
            </p>
          }
          @default {
            <p class="answered">
              <app-pill [text]="w().accepted" tone="ok" /><span class="what"
                >{{ acceptedWords() }}
                @if (proposal().reason; as words) {
                  <q class="said">{{ words }}</q>
                }
              </span>
            </p>
          }
        }
        <app-proposal-change short [change]="proposal().change" />
        <p class="why">{{ sentence()[0] }}</p>
        @if (facts().length > 0) {
          <dl class="facts">
            @for (fact of facts(); track fact.name) {
              <div>
                <dt>{{ fact.name }}</dt>
                <dd>
                  @if (fact.tip) {
                    <span class="dotted" [appTip]="fact.tip" tipReach>{{ fact.value }}</span>
                  } @else {
                    {{ fact.value }}
                  }
                </dd>
              </div>
            }
          </dl>
        }
        @if (hasMore()) {
          <app-more [label]="w().more">
            @if (sentence()[1]; as rest) {
              <p>{{ rest }}</p>
            }
            @if (fullChange()) {
              <app-proposal-change [change]="proposal().change" />
            }
            @if (previous(); as earlier) {
              <p class="previous">
                {{
                  w().proposedBefore(
                    formats().dayMonth(earlier.createdAt),
                    earlier.evidenceCount,
                    unitOf(earlier),
                    where(earlier)
                  )
                }}
                <q class="said">{{ earlier.reason }}</q> {{ w().doubled }}
              </p>
            }
            @if (proposal().status === 'pending' && acceptNote()) {
              <p>{{ acceptNote() }}</p>
            }
          </app-more>
        }
        @if (note(); as line) {
          <p role="status" [class]="line.kind === 'ok' ? 'notice-ok' : 'notice-error'">
            {{ line.text }}
          </p>
        }
        @if (rejecting()) {
          <div
            class="reject"
            role="group"
            [attr.aria-label]="w().rejectOf(title())"
            (keydown.escape)="closeReject()"
          >
            <label class="field-label">
              {{ w().whyNot }}
              <textarea
                #reasonField
                class="field"
                rows="2"
                [placeholder]="w().yourReason"
                [value]="reason()"
                [readOnly]="proposal().status !== 'pending'"
                (input)="reason.set(reasonField.value)"
              ></textarea>
            </label>
            @if (conflict(); as text) {
              <app-save-conflict [text]="text" (reloaded)="reloaded.emit()" />
            }
            <div class="bar">
              @if (proposal().status === 'pending') {
                <span class="hint">{{ w().reasonNeeded }}</span>
              }
              <span class="grow"></span>
              <button type="button" class="btn" (click)="closeReject()">
                {{ w().cancel }}
              </button>
              @if (proposal().status === 'pending') {
                <button
                  type="button"
                  class="btn primary"
                  [appWrite]="busy()"
                  [disabled]="conflict() !== null || reason().trim() === ''"
                  (click)="rejected.emit(reason().trim())"
                >
                  {{ w().reject }}
                </button>
              }
            </div>
          </div>
        }
      </div>
    </section>
  `,
  styles: `
    .card {
      margin-top: 20px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      overflow: hidden;
      background: var(--panel);
    }
    .card.answered-now {
      border-color: var(--accent-line);
    }
    .head {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-start;
      gap: 8px 12px;
      padding: 14px 14px 2px;
    }
    .ph {
      display: grid;
      flex: 1 1 260px;
      gap: 2px;
      min-width: 0;
    }
    h3 {
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    small {
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .acts {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .body {
      display: grid;
      gap: 10px;
      padding: 8px 14px 14px;
    }
    .body p {
      margin: 0;
    }
    .why {
      max-width: 68ch;
      font-size: var(--t-body);
      line-height: 1.5;
      text-wrap: pretty;
    }
    .facts {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 24px;
      margin: 0;
      font-size: var(--t-body);
    }
    .facts div {
      display: flex;
      gap: 6px;
    }
    .facts dt {
      color: var(--muted);
    }
    .facts dd {
      margin: 0;
    }
    .dotted {
      border-bottom: 1px dotted var(--line-strong);
      cursor: default;
    }
    app-more p {
      max-width: 68ch;
      margin: 0 0 8px;
      font-size: var(--t-body);
      line-height: 1.5;
    }
    .previous {
      color: var(--muted);
    }
    .said {
      color: var(--text);
      font-style: italic;
      quotes: '“' '”';
    }
    .answered {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 4px 8px;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .answered .what {
      color: var(--text);
    }
    .reject {
      display: grid;
      gap: 8px;
      padding-top: 4px;
    }
    .reject label {
      display: grid;
      gap: 4px;
    }
    .bar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }
    .grow {
      flex: 1;
    }
    .hint {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    @media (max-width: 899px) {
      .acts {
        width: 100%;
        justify-content: flex-end;
      }
    }
  `,
})
export class ProposalCard {
  readonly proposal = input.required<RuleProposal>();
  /** The rejected proposal of the same change this one repeats; `null` when none is loaded. */
  readonly previous = input<RuleProposal | null>(null);
  /** What Accept does, said before it is pressed, under More. */
  readonly acceptNote = input('');
  /** What Accept saves and evaluates again, as facts. */
  readonly accept = input<AcceptFacts | null>(null);
  readonly note = input<ProposalNote | null>(null);
  /** An answer of this card is on its way. */
  readonly busy = input(false);
  /** The field of the reason is open. */
  readonly rejecting = model(false);
  /** The words of a rejection refused as stale: Reject waits until the proposal is read again. */
  readonly conflict = input<string | null>(null);
  readonly reloaded = output();
  readonly accepted = output();
  /** The user's reason, trimmed and not empty. */
  readonly rejected = output<string>();

  protected readonly reason = signal('');
  private readonly reasonField = viewChild<ElementRef<HTMLTextAreaElement>>('reasonField');
  private readonly rejectButton = viewChild<ElementRef<HTMLButtonElement>>('rejectButton');
  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');
  private readonly injector = inject(Injector);

  private readonly i18n = inject(I18n);
  protected readonly formats = this.i18n.formats;
  protected readonly w = computed(() => this.i18n.t().settings.proposals.card);
  private readonly words = computed(() => this.i18n.t().settings.proposals.words);
  protected readonly title = computed(() => headline(this.words(), this.proposal().change));
  protected readonly from = computed(() => sourceWords(this.words(), this.proposal().source));
  protected readonly created = computed(() =>
    this.formats().moment(this.proposal().createdAt, new Date()),
  );
  protected readonly sentence = computed(() => firstSentence(this.proposal().evidence));
  /** The whole change of a rule, under More: the short lines show only the words that change. */
  protected readonly fullChange = computed(() => {
    const change = this.proposal().change;
    return change.op === 'update' && !isTitleChange(change);
  });
  protected readonly facts = computed<readonly Fact[]>(() => {
    const proposal = this.proposal();
    const w = this.w().facts;
    const facts: Fact[] = [];
    const count = proposal.evidenceCount;
    if (!new RegExp(`(^|\\D)${count}(\\D|$)`).test(this.sentence()[0])) {
      facts.push({ name: w.evidence, value: w.count(count, this.unit()), tip: null });
    }
    const accept = this.accept();
    if (proposal.status === 'pending' && accept) {
      facts.push({ name: w.saves, value: accept.saves, tip: null });
      if (accept.again !== null) {
        facts.push({ name: w.again, value: w.vacancies(accept.again), tip: null });
      }
    }
    const earlier = this.previous();
    if (earlier) {
      facts.push({
        name: w.before,
        value: this.formats().dayMonth(earlier.createdAt),
        tip: w.beforeTip(earlier.reason ?? '', earlier.evidenceCount, this.unitOf(earlier)),
      });
    }
    return facts.slice(0, 3);
  });
  protected readonly hasMore = computed(
    () =>
      this.sentence()[1] !== '' ||
      this.fullChange() ||
      this.previous() !== null ||
      (this.proposal().status === 'pending' && this.acceptNote() !== ''),
  );
  protected readonly unit = computed(() => evidenceUnit(this.words(), this.proposal().source));
  protected readonly decided = computed(() => {
    const at = this.proposal().decidedAt;
    return at ? this.formats().dayTime(at) : '';
  });
  protected readonly acceptedWords = computed(() => {
    const proposal = this.proposal();
    const w = this.w();
    const answered = w.acceptedWhere(answeredWhere(this.words(), proposal), this.decided());
    if (proposal.alreadyInPlace) return w.alreadyInPlace(answered);
    return w.savedAs(answered, isTitleChange(proposal.change), proposal.appliedTo ?? null);
  });

  constructor() {
    effect(() => {
      if (this.rejecting() && this.conflict() === null) this.reasonField()?.nativeElement.focus();
    });
  }

  protected unitOf(proposal: RuleProposal): string {
    return evidenceUnit(this.words(), proposal.source);
  }

  protected where(proposal: RuleProposal): string {
    return answeredWhere(this.words(), proposal);
  }

  protected openReject(): void {
    this.reason.set('');
    this.rejecting.set(true);
  }

  /** The focus goes back to Reject…, or to the headline when there is nothing left to reject. */
  protected closeReject(): void {
    this.rejecting.set(false);
    focusWhenRendered(this.injector, () => {
      const button = this.rejectButton()?.nativeElement;
      return button && !button.disabled ? button : this.heading().nativeElement;
    });
  }
}
