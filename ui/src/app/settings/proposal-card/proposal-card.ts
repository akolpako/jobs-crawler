import {
  Component,
  computed,
  effect,
  ElementRef,
  input,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { RuleProposal } from '../../api/proposal';
import { Pill } from '../../shared/pill/pill';
import { ProposalChange } from '../proposal-change/proposal-change';
import {
  answeredWhere,
  dayAndTime,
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
          <app-pill class="state" text="Waiting" tone="violet" />
        }
      </div>
      <div class="body">
        <app-proposal-change [change]="proposal().change" />
        <div class="evidence">
          <span class="count" [title]="countHint()"
            ><b>{{ proposal().evidenceCount }}</b
            ><span>{{ unit() }}</span></span
          >
          <span class="cap">Why the agent proposes it</span>
          <p>{{ proposal().evidence }}</p>
        </div>
        @if (previous(); as earlier) {
          <p class="previous">
            Proposed before on {{ dayAndTime(earlier.createdAt) }} with {{ earlier.evidenceCount }}
            {{ unitOf(earlier) }} and rejected {{ where(earlier) }}:
            <q class="said">{{ earlier.reason }}</q> The evidence has more than doubled since.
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
              <div class="reject" role="group" [attr.aria-label]="'Reject: ' + title()">
                <label class="field-label">
                  Why not? Kept word for word; the agent reads it before it proposes this again.
                  <textarea
                    #reasonField
                    class="field"
                    rows="2"
                    placeholder="Your reason"
                    [value]="reason()"
                    (input)="reason.set(reasonField.value)"
                    (keydown.escape)="rejecting.set(false)"
                  ></textarea>
                </label>
                <div class="bar">
                  <span class="hint">A reason is needed to reject.</span>
                  <span class="grow"></span>
                  <button type="button" class="btn" (click)="rejecting.set(false)">Cancel</button>
                  <button
                    type="button"
                    class="btn primary"
                    [disabled]="busy() || reason().trim() === ''"
                    (click)="rejected.emit(reason().trim())"
                  >
                    Reject
                  </button>
                </div>
              </div>
            </div>
          } @else {
            <div class="foot">
              <span class="what">{{ acceptNote() }}</span>
              <span class="acts">
                <button type="button" class="btn" [disabled]="busy()" (click)="openReject()">
                  Reject…
                </button>
                <button
                  type="button"
                  class="btn primary"
                  [disabled]="busy()"
                  (click)="accepted.emit()"
                >
                  Accept
                </button>
              </span>
            </div>
          }
        }
        @case ('outdated') {
          <div class="foot answered">
            <app-pill text="Outdated" /><span class="what">{{ decided() }}</span>
          </div>
        }
        @case ('rejected') {
          <div class="foot answered">
            <app-pill text="Rejected" tone="red" /><span class="what"
              >Rejected {{ where(proposal()) }} on {{ decided() }}:
              <q class="said">{{ proposal().reason }}</q></span
            >
          </div>
        }
        @default {
          <div class="foot answered">
            <app-pill text="Accepted" tone="ok" /><span class="what"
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

  protected readonly dayAndTime = dayAndTime;
  protected readonly title = computed(() => headline(this.proposal().change));
  protected readonly from = computed(() => sourceWords(this.proposal().source));
  protected readonly created = computed(() => dayAndTime(this.proposal().createdAt));
  protected readonly unit = computed(() => evidenceUnit(this.proposal().source));
  protected readonly countHint = computed(
    () => `${this.proposal().evidenceCount} ${this.unit()}: the number the proposal rests on`,
  );
  protected readonly decided = computed(() => {
    const at = this.proposal().decidedAt;
    return at ? dayAndTime(at) : '';
  });
  protected readonly acceptedWords = computed(() => {
    const proposal = this.proposal();
    const answered = `Accepted ${answeredWhere(proposal)} on ${this.decided()}`;
    if (proposal.alreadyInPlace) {
      return `${answered}. The rules were like this already: nothing was saved, nothing goes back to the checks.`;
    }
    const where = isTitleChange(proposal.change) ? 'settings' : 'criteria';
    return `${answered}, saved as ${where} version ${proposal.appliedTo ?? '?'}.`;
  });

  constructor() {
    effect(() => {
      if (this.rejecting()) this.reasonField()?.nativeElement.focus();
    });
  }

  protected unitOf(proposal: RuleProposal): string {
    return evidenceUnit(proposal.source);
  }

  protected where(proposal: RuleProposal): string {
    return answeredWhere(proposal);
  }

  protected openReject(): void {
    this.reason.set('');
    this.rejecting.set(true);
  }
}
