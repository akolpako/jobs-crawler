import { Component, computed, input } from '@angular/core';
import { RuleChange } from '../../api/proposal';
import {
  DiffPart,
  fieldsKept,
  isTitleChange,
  ruleFields,
  ruleKind,
  titleList,
  wordDiff,
} from '../proposal-words';

interface ShownField {
  readonly name: string;
  readonly before: readonly DiffPart[];
  readonly after: readonly DiffPart[];
}

/**
 * What a proposal changes: a title word as a struck or added plaque; a rule as the fields that change, now and as
 * proposed, the words that differ marked; a rule to add or remove as its fields.
 */
@Component({
  selector: 'app-proposal-change',
  template: `
    @if (title()) {
      <p class="word">
        <span class="muted">Title filter, {{ list() }}:</span>
        @if (change().op === 'add') {
          <span class="chip added">{{ change().after }}</span><span class="muted">added</span>
        } @else {
          <span class="chip removed">{{ change().before }}</span><span class="muted">removed</span>
        }
      </p>
    } @else if (change().op === 'update') {
      <div class="diff" role="table" [attr.aria-label]="'Change of the ' + kind()">
        <div role="row" class="head">
          <span role="columnheader">Field</span><span role="columnheader">Now</span
          ><span role="columnheader">Proposed</span>
        </div>
        @for (field of fields(); track field.name) {
          <div role="row">
            <span role="rowheader" class="name">{{ field.name }}</span>
            <span role="cell" class="before"
              ><span class="inl">Now </span>
              @for (part of field.before; track $index) {
                @if (part.changed) {
                  <del>{{ part.text }}</del>
                } @else {
                  <span>{{ part.text }}</span>
                }
              } @empty {
                <span class="none">none</span>
              }
            </span>
            <span role="cell" class="after"
              ><span class="inl">Proposed </span>
              @for (part of field.after; track $index) {
                @if (part.changed) {
                  <ins>{{ part.text }}</ins>
                } @else {
                  <span>{{ part.text }}</span>
                }
              } @empty {
                <span class="none">none</span>
              }
            </span>
          </div>
        }
      </div>
      @if (kept() > 0) {
        <p class="kept">
          {{ kept() }} other
          {{ kept() === 1 ? 'field stays as it is' : 'fields stay as they are' }}.
        </p>
      }
    } @else {
      <div class="diff one" role="table" [attr.aria-label]="headLabel()">
        <div role="row" class="head">
          <span role="columnheader">Field</span><span role="columnheader">{{ headLabel() }}</span>
        </div>
        @for (field of plainFields(); track field.name) {
          <div role="row">
            <span role="rowheader" class="name">{{ field.name }}</span>
            <span role="cell">
              @if (change().op === 'add') {
                <ins>{{ field.after }}</ins>
              } @else {
                <del>{{ field.before }}</del>
              }
            </span>
          </div>
        }
      </div>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .word {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px 10px;
      font-size: var(--t-body);
    }
    .muted {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .chip {
      padding: 0 8px;
      border-radius: var(--r-m);
      font: var(--t-meta) / 22px var(--font-num);
    }
    .chip.removed {
      background: var(--red-soft);
      color: var(--red);
      text-decoration: line-through;
    }
    .chip.added {
      background: var(--plus-soft);
      color: var(--plus);
    }
    .diff {
      border: 1px solid var(--line);
      border-radius: var(--r-m);
      overflow: hidden;
      font-size: var(--t-body);
      line-height: 1.45;
    }
    .diff [role='row'] {
      display: grid;
      grid-template-columns: 120px minmax(0, 1fr) minmax(0, 1fr);
      border-top: 1px solid var(--line);
    }
    .diff.one [role='row'] {
      grid-template-columns: 120px minmax(0, 1fr);
    }
    .diff [role='row'] > * {
      min-width: 0;
      padding: 8px 10px;
      overflow-wrap: anywhere;
    }
    .diff .head {
      border-top: 0;
      background: var(--panel-2);
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .name {
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    del {
      background: var(--red-soft);
      color: var(--red);
      text-decoration: none;
    }
    ins {
      background: var(--plus-soft);
      color: var(--plus);
      text-decoration: none;
    }
    .none {
      color: var(--faint);
      font-style: italic;
    }
    .inl {
      display: none;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 500;
      text-transform: uppercase;
    }
    .kept {
      margin-top: 8px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    @media (max-width: 599px) {
      .diff [role='row'],
      .diff.one [role='row'] {
        grid-template-columns: minmax(0, 1fr);
      }
      .diff .head {
        display: none;
      }
      .diff .name {
        padding-bottom: 0;
        background: var(--panel-2);
      }
      .inl {
        display: inline;
      }
    }
  `,
})
export class ProposalChange {
  readonly change = input.required<RuleChange>();

  protected readonly title = computed(() => isTitleChange(this.change()));
  protected readonly list = computed(() => titleList(this.change()));
  protected readonly kind = computed(() => ruleKind(this.change()));
  protected readonly kept = computed(() => fieldsKept(this.change()));
  protected readonly headLabel = computed(
    () => `${this.change().op === 'add' ? 'New' : 'Removed'} ${this.kind()}`,
  );
  protected readonly plainFields = computed(() => ruleFields(this.change()));
  protected readonly fields = computed<ShownField[]>(() =>
    this.plainFields().map((field) => ({
      name: field.name,
      before: field.before ? wordDiff(field.before, field.after) : [],
      after: field.after ? wordDiff(field.after, field.before) : [],
    })),
  );
}
