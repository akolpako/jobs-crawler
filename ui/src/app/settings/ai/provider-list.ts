import { Component, computed, inject, input, output } from '@angular/core';
import { ModelOptions, ProviderKind, ProviderOption } from '../../api/model';
import { I18n } from '../../i18n/i18n';
import { ProviderLogo } from '../../shared/provider-logo/provider-logo';
import { StagePicture } from '../../shared/stage-picture/stage-picture';
import { Tip } from '../../shared/tip/tip';
import { PlanDraft } from './plan-draft';
import { sentTo } from './task-models';

/** Who can do the work of the AI: a row for each provider the server knows, and one for `/jobs` in Claude Code. */
@Component({
  selector: 'app-provider-list',
  imports: [ProviderLogo, StagePicture, Tip],
  template: `
    <ul [attr.aria-label]="w().providers">
      @for (row of rows(); track row.provider) {
        <li class="prov">
          <span class="mark"><app-provider-logo [provider]="row.provider" /></span>
          <b>{{ row.name }}</b>
          <span class="about">
            @if (row.trouble) {
              <span class="bad" role="status">{{ row.trouble }}</span>
            } @else if (row.hint) {
              <code [appTip]="row.saved" tipReach>{{ row.hint }}</code>
              @if (row.unchecked) {
                <span>{{ w().notChecked }}</span>
              }
              <span>{{ row.gets }}</span>
            }
          </span>
          <button
            type="button"
            class="btn"
            aria-haspopup="dialog"
            [attr.aria-label]="w().action(row.action, row.name)"
            (click)="opened.emit(row.provider)"
          >
            {{ row.action }}
          </button>
        </li>
      }
      @if (skill()) {
        <li class="prov">
          <span class="mark"><app-stage-picture key="collect" /></span>
          <b>{{ w().skill }}</b>
          <span class="about">
            @if (lastUsed(); as at) {
              <span [appTip]="w().usedTip" tipReach>{{ w().used(at) }}</span>
              <span>{{ w().subscription }}</span>
            } @else {
              <span>{{ w().noApiKey }}</span>
            }
          </span>
          <button
            type="button"
            class="btn"
            aria-haspopup="dialog"
            [attr.aria-label]="w().action(skillAction(), w().skill)"
            (click)="opened.emit('skill')"
          >
            {{ skillAction() }}
          </button>
        </li>
      }
    </ul>
  `,
  styles: `
    ul {
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .prov {
      display: grid;
      grid-template-columns: 36px 170px minmax(0, 1fr) auto;
      align-items: center;
      gap: 4px 12px;
      min-height: 57px;
      padding: 8px 0;
      border-bottom: 1px solid var(--line);
    }
    .mark {
      display: grid;
      place-items: center;
      width: 36px;
      height: 36px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-m);
      --logo: 20px;
    }
    .mark app-stage-picture {
      width: 26px;
      height: 26px;
    }
    b {
      font-weight: 500;
    }
    .about {
      display: flex;
      flex-wrap: wrap;
      gap: 2px 10px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    code {
      padding: 0;
      border: 0;
      background: none;
      color: var(--text);
    }
    .bad {
      color: var(--red);
    }
    @media (max-width: 899.98px) {
      .prov {
        grid-template-columns: 36px minmax(0, 1fr) auto;
      }
      .about {
        grid-row: 2;
        grid-column: 2 / -1;
      }
      .btn {
        min-height: 40px;
      }
    }
  `,
})
export class ProviderList {
  private readonly i18n = inject(I18n);
  protected readonly w = computed(() => this.i18n.t().settings.aiPlan);

  readonly options = input.required<ModelOptions>();
  readonly draft = input.required<PlanDraft>();
  /** Whether the list has a row for the `/jobs` skill. */
  readonly skill = input(true);
  /** When Claude Code last called this server, in words; `null` when it never did. */
  readonly lastUsed = input.required<string | null>();
  /** The provider, or the skill, whose dialog the user asks for. */
  readonly opened = output<ProviderKind | 'skill'>();

  protected readonly skillAction = computed(() =>
    this.lastUsed() ? this.w().howToUse : this.w().setUp,
  );
  protected readonly rows = computed(() =>
    this.options().providers.map((provider) => ({
      provider: provider.provider,
      name: provider.name,
      hint: provider.hint === null ? '' : `…${provider.hint}`,
      saved: this.saved(provider),
      unchecked: provider.state === 'unchecked',
      trouble: this.trouble(provider),
      gets: this.gets(provider.provider),
      action: this.action(provider),
    })),
  );

  private action({ state }: ProviderOption): string {
    if (state === 'missing') return this.w().setUp;
    return state === 'rejected' || state === 'unreadable' ? this.w().replaceKey : this.w().change;
  }

  private trouble({ state, name, hint }: ProviderOption): string | null {
    if (state === 'rejected') return this.w().rejected(name, hint ?? '');
    return state === 'unreadable' ? this.w().unreadable(hint ?? '') : null;
  }

  private gets(provider: ProviderKind): string {
    const sent = sentTo(this.options(), this.draft(), provider);
    if (sent.length === 0) return this.w().notUsed;
    return this.w().gets(sent.map((kind) => this.w().sent[kind]).join(', '));
  }

  private saved({ state, savedAt, checkedAt, checkOutcome }: ProviderOption): string {
    const day = (at: string) => this.i18n.formats().moment(at, new Date());
    const parts = savedAt ? [this.w().savedAt(day(savedAt))] : [];
    if (state === 'accepted') {
      const silent = checkOutcome === 'unreachable' && checkedAt;
      if (checkOutcome === 'accepted' && checkedAt) parts.push(this.w().acceptedAt(day(checkedAt)));
      if (silent) parts.push(this.w().notReached(day(checkedAt)));
    }
    return parts.join(', ');
  }
}
