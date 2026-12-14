import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { RuleChange } from '../../api/proposal';
import {
  changeHunks,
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
 * proposed, the words that differ marked; a rule to add or remove as its fields. `short` gives only the words that
 * change, an arrow between the old and the new. Removed words are also struck through and added ones underlined, so
 * that colour is not the only sign.
 */
@Component({
  selector: 'app-proposal-change',
  template: `
    @if (short()) {
      @if (!title()) {
        <div class="short" role="list" [attr.aria-label]="w().changeOf(kind())">
          @for (field of plainFields(); track field.name) {
            <div class="pchg" role="listitem">
              <span class="fld">{{ field.name }}</span>
              <span>
                @if (change().op === 'add') {
                  <ins>{{ field.after }}</ins>
                } @else if (change().op === 'remove') {
                  <del>{{ field.before }}</del>
                } @else {
                  @let parts = hunks(field.before, field.after);
                  @for (part of parts; track $index) {
                    @if (part.kind === 'ins' && parts[$index - 1]?.kind === 'del') {
                      <span class="to"> → </span>
                    }
                    @switch (part.kind) {
                      @case ('del') {
                        <del>{{ part.text }}</del>
                      }
                      @case ('ins') {
                        <ins>{{ part.text }}</ins>
                      }
                      @default {
                        <span>{{ part.text }}</span>
                      }
                    }
                  }
                }
              </span>
            </div>
          }
        </div>
      }
    } @else if (title()) {
      <p class="word">
        <span class="muted">{{ w().titleFilter(list()) }}</span>
        @if (change().op === 'add') {
          <span class="chip added">{{ change().after }}</span><span class="muted">{{
            w().added
          }}</span>
        } @else {
          <span class="chip removed">{{ change().before }}</span><span class="muted">{{
            w().removed
          }}</span>
        }
      </p>
    } @else if (change().op === 'update') {
      <div class="diff" role="table" [attr.aria-label]="w().changeOf(kind())">
        <div role="row" class="head">
          <span role="columnheader">{{ w().field }}</span><span role="columnheader">{{
            w().now
          }}</span
          ><span role="columnheader">{{ w().proposed }}</span>
        </div>
        @for (field of fields(); track field.name) {
          <div role="row">
            <span role="rowheader" class="name">{{ field.name }}</span>
            <span role="cell" class="before"
              ><span class="inl">{{ w().now }} </span>
              @for (part of field.before; track $index) {
                @if (part.changed) {
                  <del>{{ part.text }}</del>
                } @else {
                  <span>{{ part.text }}</span>
                }
              } @empty {
                <span class="none">{{ w().none }}</span>
              }
            </span>
            <span role="cell" class="after"
              ><span class="inl">{{ w().proposed }} </span>
              @for (part of field.after; track $index) {
                @if (part.changed) {
                  <ins>{{ part.text }}</ins>
                } @else {
                  <span>{{ part.text }}</span>
                }
              } @empty {
                <span class="none">{{ w().none }}</span>
              }
            </span>
          </div>
        }
      </div>
      @if (kept() > 0) {
        <p class="kept">
          {{ w().kept(kept()) }}
        </p>
      }
    } @else {
      <div class="diff one" role="table" [attr.aria-label]="headLabel()">
        <div role="row" class="head">
          <span role="columnheader">{{ w().field }}</span><span role="columnheader">{{
            headLabel()
          }}</span>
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
    .short {
      display: grid;
      gap: 2px;
    }
    .pchg {
      display: grid;
      grid-template-columns: 120px minmax(0, 1fr);
      gap: 2px 10px;
      font-size: var(--t-body);
      line-height: 1.45;
    }
    .pchg .fld {
      padding-top: 2px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .pchg del {
      background: var(--red-soft);
      color: var(--red);
    }
    .pchg ins {
      background: var(--plus-soft);
      color: var(--plus);
    }
    @media (max-width: 899px) {
      .pchg {
        grid-template-columns: minmax(0, 1fr);
      }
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
    }
    ins {
      background: var(--plus-soft);
      color: var(--plus);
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
  /** Only the words that change, field by field; nothing for a title word, which the headline names. */
  readonly short = input(false, { transform: booleanAttribute });
  protected readonly hunks = changeHunks;

  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.proposals.change);
  private readonly words = computed(() => this.t().settings.proposals.words);
  protected readonly title = computed(() => isTitleChange(this.change()));
  protected readonly list = computed(() => titleList(this.words(), this.change()));
  protected readonly kind = computed(() => ruleKind(this.words(), this.change()));
  protected readonly kept = computed(() => fieldsKept(this.change()));
  protected readonly headLabel = computed(() =>
    this.change().op === 'add' ? this.w().newRule(this.kind()) : this.w().removedRule(this.kind()),
  );
  protected readonly plainFields = computed(() => ruleFields(this.words(), this.change()));
  protected readonly fields = computed<ShownField[]>(() =>
    this.plainFields().map((field) => ({
      name: field.name,
      before: field.before ? wordDiff(field.before, field.after) : [],
      after: field.after ? wordDiff(field.after, field.before) : [],
    })),
  );
}
