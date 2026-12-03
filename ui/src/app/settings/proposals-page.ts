import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { ProposalStatus, RuleProposal } from '../api/proposal';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { ProposalCard, ProposalNote } from './proposal-card/proposal-card';
import { headline, isTitleChange, onlyWeightsOrLabels, ruleKind } from './proposal-words';

type Filter = ProposalStatus | 'all';

const SEGMENTS: readonly (readonly [Filter, string])[] = [
  ['pending', 'Waiting'],
  ['accepted', 'Accepted'],
  ['rejected', 'Rejected'],
  ['outdated', 'Outdated'],
  ['all', 'All'],
];

/**
 * The agent's proposals to change the criteria and the title filter, with a filter by status; Waiting is open first.
 * An answered card stays where it was with the line its answer left until the filter or the page changes. Accepting a
 * change of the criteria that sends vacancies back to evaluation asks first, with how many; the title filter, a
 * weight or a label is saved at once.
 */
@Component({
  selector: 'app-proposals-page',
  imports: [Toolbar, ProposalCard, EmptyState],
  template: `
    <div class="page">
      <div class="screen-head">
        <div>
          <h2>Proposals</h2>
          <p>
            Changes to the criteria and the title filter that the agent proposes from your reject
            reasons, its Other marks and the title audit. An accepted one is saved as your own edit
            would be.
          </p>
        </div>
      </div>
      @if (loadError(); as message) {
        <p class="notice-error" role="alert">{{ message }}</p>
      } @else if (proposals.isLoading() && all().length === 0) {
        <p class="text-sm text-muted" role="status">Loading…</p>
      } @else {
        <app-toolbar
          segmentsLabel="Status"
          [segments]="segments()"
          [selected]="filter()"
          (selectedChange)="pick($event)"
        />
        @for (proposal of shown(); track proposal.id) {
          <app-proposal-card
            [proposal]="proposal"
            [previous]="previousOf(proposal)"
            [acceptNote]="acceptNote(proposal)"
            [note]="notes()[proposal.id] ?? null"
            [busy]="busy() === proposal.id"
            [rejecting]="rejecting() === proposal.id"
            (rejectingChange)="rejecting.set($event ? proposal.id : null)"
            (accepted)="accept(proposal)"
            (rejected)="reject(proposal, $event)"
          />
        } @empty {
          <div class="nothing">
            @if (filter() === 'pending') {
              <app-empty-state
                kind="empty"
                title="No proposals wait"
                text="At the end of /jobs evaluate the agent proposes a change when a reject reason, an Other mark or a word of the title filter comes up often enough."
                [actionLabel]="all().length > 0 ? 'Show all' : undefined"
                (action)="pick('all')"
              />
            } @else {
              <app-empty-state kind="empty" title="None here" text="No proposal has this status." />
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

  protected readonly proposals = this.api.ruleProposals();
  private readonly criteria = this.api.criteria();

  protected readonly filter = signal<Filter>('pending');
  /** The lines the answers given here left, by proposal id; gone with the next filter. */
  protected readonly notes = signal<Readonly<Record<string, ProposalNote>>>({});
  protected readonly busy = signal<string | null>(null);
  protected readonly rejecting = signal<string | null>(null);
  /** How many evaluated vacancies a new version of the criteria sends back; `null` until read. */
  private readonly reevaluated = signal<number | null>(null);

  protected readonly all = computed(() => this.proposals.value());
  protected readonly loadError = computed(() => {
    const error = this.proposals.error();
    return error ? problemMessage(error) : null;
  });
  protected readonly segments = computed<Segment[]>(() =>
    SEGMENTS.map(([id, label]) => ({
      id,
      label,
      count: id === 'all' ? this.all().length : this.all().filter((p) => p.status === id).length,
    })),
  );
  /** Waiting keeps the cards answered here, so an answer does not move the page under the pointer. */
  protected readonly shown = computed(() => {
    const filter = this.filter();
    const notes = this.notes();
    return this.all().filter(
      (p) => filter === 'all' || p.status === filter || (filter === 'pending' && p.id in notes),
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
    if (isTitleChange(change)) {
      return change.op === 'remove' && change.target === 'title_pass'
        ? `Accepting saves the title filter at once. Titles that only “${String(change.before)}” let through are dropped at the next collection; vacancies stored already stay.`
        : 'Accepting saves the title filter at once; vacancies stored already stay as they are.';
    }
    const version = this.nextVersion();
    if (onlyWeightsOrLabels(change)) {
      return `Accepting saves ${version}. Only a weight or a label changes: scores are counted again, nothing goes back to the checks.`;
    }
    const count = this.reevaluated();
    return count === null
      ? `Accepting saves ${version}; evaluated vacancies go back to the checks.`
      : `Accepting saves ${version}: ${count} evaluated ${count === 1 ? 'vacancy goes' : 'vacancies go'} back to the checks and ${count === 1 ? 'is' : 'are'} evaluated again by the next /jobs evaluate.`;
  }

  protected async accept(proposal: RuleProposal): Promise<void> {
    const change = proposal.change;
    let count: number | null = null;
    if (!isTitleChange(change) && !onlyWeightsOrLabels(change)) {
      try {
        count = (await this.api.reevaluation()).count;
      } catch (error) {
        this.note(proposal.id, { kind: 'error', text: problemMessage(error) });
        return;
      }
      this.reevaluated.set(count);
      const yes = await this.confirmation.ask({
        title: `Accept: ${headline(change).replace(/^./, (first) => first.toLowerCase())}?`,
        text: `${this.capital(this.nextVersion())} is saved with this change. ${count} evaluated ${count === 1 ? 'vacancy goes' : 'vacancies go'} back to the checks and ${count === 1 ? 'is' : 'are'} evaluated again by the next /jobs evaluate.`,
        confirm: 'Accept and evaluate again',
      });
      if (!yes) return;
    }
    await this.answer(proposal, { decision: 'accepted', reason: null }, (stored) =>
      this.acceptedNote(stored, count),
    );
  }

  protected async reject(proposal: RuleProposal, reason: string): Promise<void> {
    await this.answer(proposal, { decision: 'rejected', reason }, () => ({
      kind: 'ok',
      text: 'Rejected. The agent proposes it again only when the evidence has doubled.',
    }));
  }

  private async answer(
    proposal: RuleProposal,
    answer: { decision: 'accepted' | 'rejected'; reason: string | null },
    noteOf: (stored: RuleProposal) => ProposalNote,
  ): Promise<void> {
    this.busy.set(proposal.id);
    try {
      const stored = await this.api.decideProposal(proposal.id, answer);
      this.proposals.value.update((list) => list.map((p) => (p.id === stored.id ? stored : p)));
      this.rejecting.set(null);
      this.note(proposal.id, noteOf(stored));
      this.pipeline.reload();
      if (stored.status === 'accepted' && !isTitleChange(stored.change)) this.criteria.reload();
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) {
        this.rejecting.set(null);
        this.note(proposal.id, {
          kind: 'error',
          text: 'This proposal was answered in the chat meanwhile. The page shows it as stored now.',
        });
        this.proposals.reload();
        this.pipeline.reload();
        return;
      }
      this.note(proposal.id, { kind: 'error', text: problemMessage(error) });
    } finally {
      this.busy.set(null);
    }
  }

  private acceptedNote(stored: RuleProposal, count: number | null): ProposalNote {
    const change = stored.change;
    if (stored.status === 'outdated') {
      return {
        kind: 'error',
        text: `Not applied: the ${ruleKind(change)} changed since the proposal. Make the change in ${isTitleChange(change) ? 'Title filter' : 'Criteria'} if you still want it.`,
      };
    }
    if (stored.alreadyInPlace) {
      return { kind: 'ok', text: 'Accepted. The rules were like this already: nothing was saved.' };
    }
    if (isTitleChange(change)) {
      return {
        kind: 'ok',
        text: `Accepted. Title filter saved as settings version ${stored.appliedTo}.`,
      };
    }
    const back =
      count === null
        ? ' Only a weight or a label changed: scores are counted again.'
        : ` ${count} ${count === 1 ? 'vacancy went' : 'vacancies went'} back to the checks.`;
    return { kind: 'ok', text: `Accepted. Criteria version ${stored.appliedTo} is saved.${back}` };
  }

  private note(id: string, note: ProposalNote): void {
    this.notes.update((notes) => ({ ...notes, [id]: note }));
  }

  /** "criteria version 8", or "a new version of the criteria" before the criteria are read. */
  private nextVersion(): string {
    return this.criteria.hasValue()
      ? `criteria version ${this.criteria.value().version + 1}`
      : 'a new version of the criteria';
  }

  private capital(text: string): string {
    return text.replace(/^./, (first) => first.toUpperCase());
  }
}
