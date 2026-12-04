import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { RuleProposal } from '../../api/proposal';
import { I18n } from '../../i18n/i18n';
import { Pill } from '../../shared/pill/pill';
import { ProposalChange } from '../proposal-change/proposal-change';
import {
  answeredWhere,
  evidenceUnit,
  headline,
  isTitleChange,
  sourceWords,
} from '../proposal-words';

/** The line an answer given on this page leaves on its card until the page or the filter changes. */
export interface ProposalNote {
  readonly kind: 'ok' | 'error';
  readonly text: string;
}

/**
 * One proposal: what it changes, the evidence with the figure it rests on, an earlier rejection of the same change,
 * and in the foot either what Accept does with Accept and Reject…, the reason being typed, or the answer given.
 */
@Component({
  selector: 'app-proposal-card',
  imports: [Pill, ProposalChange],
  template: `
    <section class="card" [class.answered-now]="note() !== null" [attr.aria-label]="title()">
      <div class="head">
        <h3>{{ title() }}</h3>
        <small>{{ from() }} · {{ created() }}</small>
        @if (proposal().status === 'pending') {
          <app-pill class="state" [text]="w().waiting" tone="violet" />
        }
      </div>
      <div class="body">
        <app-proposal-change [change]="proposal().change" />
        <div class="evidence">
          <span class="count" [title]="countHint()"
            ><b>{{ formats().number(proposal().evidenceCount) }}</b
            ><span>{{ unit() }}</span></span
          >
          <span class="cap">{{ w().why }}</span>
          <p>{{ proposal().evidence }}</p>
        </div>
        @if (previous(); as earlier) {
          <p class="previous">
            {{
              w().proposedBefore(
                formats().dayTime(earlier.createdAt),
                earlier.evidenceCount,
                unitOf(earlier),
                where(earlier)
              )
            }}
            <q class="said">{{ earlier.reason }}</q> {{ w().doubled }}
          </p>
        }
        @if (note(); as line) {
          <p role="status" [class]="line.kind === 'ok' ? 'notice-ok' : 'notice-error'">
            {{ line.text }}
          </p>
        }
      </div>
      @switch (proposal().status) {
        @case ('pending') {
          @if (rejecting()) {
            <div class="foot">
              <div class="reject" role="group" [attr.aria-label]="w().rejectOf(title())">
                <label class="field-label">
                  {{ w().whyNot }}
                  <textarea
                    #reasonField
                    class="field"
                    rows="2"
                    [placeholder]="w().yourReason"
                    [value]="reason()"
                    (input)="reason.set(reasonField.value)"
                    (keydown.escape)="rejecting.set(false)"
                  ></textarea>
                </label>
                <div class="bar">
                  <span class="hint">{{ w().reasonNeeded }}</span>
                  <span class="grow"></span>
                  <button type="button" class="btn" (click)="rejecting.set(false)">
                    {{ w().cancel }}
                  </button>
                  <button
                    type="button"
                    class="btn primary"
                    [disabled]="busy() || reason().trim() === ''"
                    (click)="rejected.emit(reason().trim())"
                  >
                    {{ w().reject }}
                  </button>
                </div>
              </div>
            </div>
          } @else {
            <div class="foot">
              <span class="what">{{ acceptNote() }}</span>
              <span class="acts">
                <button type="button" class="btn" [disabled]="busy()" (click)="openReject()">
                  {{ w().rejectGo }}
                </button>
                <button
                  type="button"
                  class="btn primary"
                  [disabled]="busy()"
                  (click)="accepted.emit()"
                >
                  {{ w().accept }}
                </button>
              </span>
            </div>
          }
        }
        @case ('outdated') {
          <div class="foot answered">
            <app-pill [text]="w().outdated" /><span class="what">{{ decided() }}</span>
          </div>
        }
        @case ('rejected') {
          <div class="foot answered">
            <app-pill [text]="w().rejected" tone="red" /><span class="what"
              >{{ w().rejectedWhere(where(proposal()), decided()) }}
              <q class="said">{{ proposal().reason }}</q></span
            >
          </div>
        }
        @default {
          <div class="foot answered">
            <app-pill [text]="w().accepted" tone="ok" /><span class="what"
              >{{ acceptedWords() }}
              @if (proposal().reason; as words) {
                <q class="said">{{ words }}</q>
              }
            </span>
          </div>
        }
      }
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
      align-items: baseline;
      gap: 4px 8px;
      padding: 10px 14px;
      border-bottom: 1px solid var(--line);
      background: var(--panel-2);
    }
    h3 {
      font-size: var(--t-body);
      font-weight: 500;
    }
    small {
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .state {
      margin-left: auto;
    }
    .body {
      display: grid;
      gap: 12px;
      padding: 12px 14px 14px;
    }
    .body .notice-ok,
    .body .notice-error {
      margin: 0;
    }
    .evidence {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr);
      gap: 2px 14px;
      align-items: start;
    }
    .count {
      grid-row: span 2;
      min-width: 56px;
      padding: 6px 8px;
      border-radius: var(--r-m);
      background: var(--accent-soft);
      color: var(--accent-strong);
      text-align: center;
    }
    .count b {
      display: block;
      font-size: var(--t-title);
      font-weight: 500;
      line-height: 1.1;
      font-variant-numeric: tabular-nums;
    }
    .count span {
      font-size: var(--t-meta);
    }
    .cap {
      align-self: end;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .evidence p {
      font-size: var(--t-body);
      line-height: 1.5;
    }
    .previous {
      padding: 8px 10px;
      border-left: 3px solid var(--line-strong);
      color: var(--muted);
      font-size: var(--t-meta);
      line-height: 1.5;
    }
    .said {
      color: var(--text);
      font-style: italic;
      quotes: '“' '”';
    }
    .foot {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 12px;
      padding: 10px 14px;
      border-top: 1px solid var(--line);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .what {
      flex: 1;
      min-width: 220px;
      line-height: 1.5;
    }
    .answered .what {
      color: var(--text);
      font-size: var(--t-body);
    }
    .acts {
      display: flex;
      gap: 8px;
      margin-left: auto;
    }
    .reject {
      display: grid;
      gap: 8px;
      width: 100%;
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
    @media (max-width: 599px) {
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
  /** What Accept does, said before it is pressed. */
  readonly acceptNote = input('');
  readonly note = input<ProposalNote | null>(null);
  /** An answer of this card is on its way. */
  readonly busy = input(false);
  /** The field of the reason is open. */
  readonly rejecting = model(false);
  readonly accepted = output();
  /** The user's reason, trimmed and not empty. */
  readonly rejected = output<string>();

  protected readonly reason = signal('');
  private readonly reasonField = viewChild<ElementRef<HTMLTextAreaElement>>('reasonField');

  private readonly i18n = inject(I18n);
  protected readonly formats = this.i18n.formats;
  protected readonly w = computed(() => this.i18n.t().settings.proposals.card);
  private readonly words = computed(() => this.i18n.t().settings.proposals.words);
  protected readonly title = computed(() => headline(this.words(), this.proposal().change));
  protected readonly from = computed(() => sourceWords(this.words(), this.proposal().source));
  protected readonly created = computed(() => this.formats().dayTime(this.proposal().createdAt));
  protected readonly unit = computed(() => evidenceUnit(this.words(), this.proposal().source));
  protected readonly countHint = computed(() =>
    this.w().countHint(this.proposal().evidenceCount, this.unit()),
  );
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
      if (this.rejecting()) this.reasonField()?.nativeElement.focus();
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
}
