import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { problemMessage } from '../api/problem';
import { ProposalStatus, RuleProposal } from '../api/proposal';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { Writes } from '../shared/writes';
import { AcceptFacts, ProposalCard, ProposalNote } from './proposal-card/proposal-card';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { headline, isTitleChange, onlyWeightsOrLabels, ruleKind } from './proposal-words';

type Filter = ProposalStatus | 'all';

const SEGMENTS: readonly Filter[] = ['pending', 'accepted', 'rejected', 'outdated', 'all'];

/**
 * The agent's proposals to change the criteria and the title filter, with a filter by status; Waiting is open first.
 * An answered card stays where it was with the line its answer left until the filter or the page changes. Accepting a
 * change of the criteria that sends vacancies back to evaluation asks first, with how many; the title filter, a
 * weight or a label is saved at once.
 */
@Component({
  selector: 'app-proposals-page',
  imports: [Toolbar, ProposalCard, EmptyState, LoadProblem],
  template: `
    <div class="page">
      <div class="screen-head">
        <div>
          <h2>{{ t().settings.parts.proposals }}</h2>
        </div>
      </div>
      @if (loadError(); as message) {
        <app-load-problem [text]="message" (retried)="proposals.reload()" />
      } @else if (proposals.isLoading() && all().length === 0) {
        <p class="text-sm text-muted" role="status">{{ t().common.loading }}</p>
      } @else {
        <app-toolbar
          [segmentsLabel]="w().status"
          [segments]="segments()"
          [selected]="filter()"
          (selectedChange)="pick($event)"
        />
        @for (proposal of shown(); track proposal.id) {
          <app-proposal-card
            [proposal]="proposal"
            [previous]="previousOf(proposal)"
            [acceptNote]="acceptNote(proposal)"
            [accept]="acceptFacts(proposal)"
            [note]="notes()[proposal.id] ?? null"
            [busy]="writes.has(target(proposal))"
            [rejecting]="rejecting() === proposal.id"
            [conflict]="rejecting() === proposal.id ? conflict() : null"
            (reloaded)="reloadKeeping(proposal.id)"
            (rejectingChange)="rejecting.set($event ? proposal.id : null)"
            (accepted)="accept(proposal)"
            (rejected)="reject(proposal, $event)"
          />
        } @empty {
          <div class="nothing">
            @if (filter() === 'pending') {
              <app-empty-state
                kind="empty"
                [title]="w().noneWait"
                [text]="w().noneWaitText"
                [actionLabel]="all().length > 0 ? w().showAll : undefined"
                (action)="pick('all')"
              />
            } @else {
              <app-empty-state kind="empty" [title]="w().noneHere" [text]="w().noneHereText" />
            }
          </div>
        }
      }
    </div>
  `,
  styles: `
    .page {
      max-width: 820px;
      padding-bottom: 32px;
    }
    .nothing {
      margin-top: 20px;
    }
  `,
})
export class ProposalsPage {
  private readonly api = inject(JobsApi);
  private readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);
  protected readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.proposals.page);
  private readonly words = computed(() => this.t().settings.proposals.words);

  protected readonly proposals = this.api.ruleProposals();
  private readonly criteria = this.api.criteria();

  protected readonly filter = signal<Filter>('pending');
  /** The lines the answers given here left, by proposal id; gone with the next filter. */
  protected readonly notes = signal<Readonly<Record<string, ProposalNote>>>({});
  protected readonly writes = inject(Writes);
  protected readonly rejecting = signal<string | null>(null);
  /** The words of a rejection refused as the proposal changed meanwhile; `null` once it is read again. */
  protected readonly conflict = linkedSignal<string | null, string | null>({
    source: () => this.rejecting(),
    computation: () => null,
  });
  /** How many evaluated vacancies a new version of the criteria sends back; `null` until read. */
  private readonly reevaluated = signal<number | null>(null);

  protected readonly all = computed(() => this.proposals.value());
  protected readonly loadError = computed(() => {
    const error = this.proposals.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly segments = computed<Segment[]>(() =>
    SEGMENTS.map((id) => ({
      id,
      label: this.w().segments[id],
      count: id === 'all' ? this.all().length : this.all().filter((p) => p.status === id).length,
    })),
  );
  /**
   * Waiting keeps the cards answered here, so an answer does not move the page under the pointer, and the card with
   * the field of a reason open, so a list read again does not take the typed words away.
   */
  protected readonly shown = computed(() => {
    const filter = this.filter();
    const notes = this.notes();
    const rejecting = this.rejecting();
    return this.all().filter(
      (p) =>
        filter === 'all' ||
        p.status === filter ||
        (filter === 'pending' && (p.id in notes || p.id === rejecting)),
    );
  });

  constructor() {
    this.api.reevaluation().then(
      ({ count }) => this.reevaluated.set(count),
      () => this.reevaluated.set(null),
    );
  }

  protected pick(filter: string): void {
    this.filter.set(filter as Filter);
    this.notes.set({});
    this.rejecting.set(null);
  }

  protected previousOf(proposal: RuleProposal): RuleProposal | null {
    const id = proposal.previous;
    return id === null ? null : (this.all().find((p) => p.id === id) ?? null);
  }

  /** What Accept does: the title filter is saved, a weight or a label rescores, a rule sends vacancies back. */
  protected acceptNote(proposal: RuleProposal): string {
    const change = proposal.change;
    const w = this.w().acceptNote;
    if (isTitleChange(change)) {
      return change.op === 'remove' && change.target === 'title_pass'
        ? w.titlePassRemoved(String(change.before))
        : w.title;
    }
    const version = this.nextVersion();
    if (onlyWeightsOrLabels(change)) return w.weights(version);
    const count = this.reevaluated();
    return count === null ? w.rule(version) : w.ruleCounted(version, count);
  }

  /** What Accept saves and how many vacancies it sends back, as facts of the card. */
  protected acceptFacts(proposal: RuleProposal): AcceptFacts {
    const change = proposal.change;
    if (isTitleChange(change)) return { saves: this.w().titleFilter, again: null };
    return {
      saves: this.nextVersion(),
      again: onlyWeightsOrLabels(change) ? null : this.reevaluated(),
    };
  }

  /** The target of the writes of one card. */
  protected target(proposal: RuleProposal): string {
    return `proposal:${proposal.id}`;
  }

  protected accept(proposal: RuleProposal): Promise<void> {
    return this.writes.run(this.target(proposal), () => this.askAndAccept(proposal));
  }

  protected reject(proposal: RuleProposal, reason: string): Promise<void> {
    return this.writes.run(this.target(proposal), () =>
      this.answer(proposal, { decision: 'rejected', reason }, () => ({
        kind: 'ok',
        text: this.w().rejected,
      })),
    );
  }

  private async askAndAccept(proposal: RuleProposal): Promise<void> {
    const change = proposal.change;
    let count: number | null = null;
    if (!isTitleChange(change) && !onlyWeightsOrLabels(change)) {
      try {
        count = (await this.api.reevaluation()).count;
      } catch (error) {
        this.note(proposal.id, { kind: 'error', text: problemMessage(error, this.t().problem) });
        return;
      }
      this.reevaluated.set(count);
      const yes = await this.confirmation.ask({
        title: this.w().question.title(
          headline(this.words(), change).replace(/^./, (first) => first.toLowerCase()),
        ),
        text: this.w().question.text(this.capital(this.nextVersion()), count),
        confirm: this.w().question.confirm,
      });
      if (!yes) return;
    }
    await this.answer(proposal, { decision: 'accepted', reason: null }, (stored) =>
      this.acceptedNote(stored, count),
    );
  }

  /**
   * Reads the stored proposals after a refused rejection. The field keeps the reason; a proposal answered meanwhile
   * takes none any more, and says so.
   */
  protected async reloadKeeping(id: string): Promise<void> {
    let stored: RuleProposal[];
    try {
      stored = await this.api.readRuleProposals();
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    if (stored.find((p) => p.id === id)?.status !== 'pending') {
      this.note(id, { kind: 'error', text: this.w().reasonNotSaved });
    }
    this.take(stored);
    this.conflict.set(null);
  }

  private async answer(
    proposal: RuleProposal,
    answer: { decision: 'accepted' | 'rejected'; reason: string | null },
    noteOf: (stored: RuleProposal) => ProposalNote,
  ): Promise<void> {
    // The open field of a reason may be another card's: an answer here leaves it and its refusal alone.
    if (this.rejecting() === proposal.id) this.conflict.set(null);
    try {
      const stored = await this.api.decideProposal(proposal.id, answer);
      this.proposals.value.update((list) => list.map((p) => (p.id === stored.id ? stored : p)));
      this.closeReason(proposal.id);
      this.note(proposal.id, noteOf(stored));
      this.pipeline.reload();
      if (stored.status === 'accepted' && !isTitleChange(stored.change)) this.criteria.reload();
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) {
        this.pipeline.reload();
        // A typed reason stays in its field until the user reads the proposal again.
        if (answer.decision === 'rejected' && this.rejecting() === proposal.id) {
          this.conflict.set(this.w().changedMeanwhile);
          return;
        }
        this.closeReason(proposal.id);
        this.note(proposal.id, {
          kind: 'error',
          text: this.w().answeredInChat,
        });
        await this.readAgain();
        return;
      }
      this.note(proposal.id, { kind: 'error', text: problemMessage(error, this.t().problem) });
    }
  }

  /** The card stays busy until it shows what is stored: a press on the old state would be refused again. */
  private async readAgain(): Promise<void> {
    try {
      this.take(await this.api.readRuleProposals());
    } catch {
      // The line of the card says the refusal all the same; the next answer is refused again and reads again.
    }
  }

  /**
   * Shows the proposals as read, an answered one staying answered: a list read for one card may have left the server
   * before the answer of another.
   */
  private take(stored: RuleProposal[]): void {
    const shown = new Map(this.all().map((p) => [p.id, p]));
    this.proposals.value.set(
      stored.map((read) => {
        const known = shown.get(read.id);
        return read.status === 'pending' && known && known.status !== 'pending' ? known : read;
      }),
    );
  }

  private closeReason(id: string): void {
    if (this.rejecting() === id) this.rejecting.set(null);
  }

  private acceptedNote(stored: RuleProposal, count: number | null): ProposalNote {
    const change = stored.change;
    if (stored.status === 'outdated') {
      return {
        kind: 'error',
        text: this.w().outdated(ruleKind(this.words(), change), isTitleChange(change)),
      };
    }
    if (stored.alreadyInPlace) {
      return { kind: 'ok', text: this.w().alreadyInPlace };
    }
    if (isTitleChange(change)) {
      return {
        kind: 'ok',
        text: this.w().titleSaved(stored.appliedTo ?? 0),
      };
    }
    return { kind: 'ok', text: this.w().criteriaSaved(stored.appliedTo ?? 0, count) };
  }

  private note(id: string, note: ProposalNote): void {
    this.notes.update((notes) => ({ ...notes, [id]: note }));
  }

  /** "criteria version 8", or "a new version of the criteria" before the criteria are read. */
  private nextVersion(): string {
    return this.criteria.hasValue()
      ? this.w().criteriaVersion(this.criteria.value().version + 1)
      : this.w().newCriteriaVersion;
  }

  private capital(text: string): string {
    return text.replace(/^./, (first) => first.toUpperCase());
  }
}
