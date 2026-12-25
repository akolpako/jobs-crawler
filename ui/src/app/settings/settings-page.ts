import { Component, computed, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { injectPath } from '../routing/current-url';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';

/**
 * Settings with a part per item: the agent's proposals first, next to what they change; what the search uses, then
 * the data it grows and its export and import; the AI of this machine and the language last. How the open part works
 * is the one collapsed hint of the screen; Language and Export / import have none. Under 900px the parts are one select,
 * with a button beside it for each part where something waits.
 */
@Component({
  selector: 'app-settings-page',
  imports: [RouterOutlet, SidePanel, ScreenNav, Sheet, StageHint],
  template: `
    <app-side-panel [title]="t().settings.title">
      <app-screen-nav
        [label]="t().settings.title"
        [entries]="parts()"
        [selected]="part()"
        phoneSelect
        (picked)="open($event)"
      />
      @if (hint(); as paragraphs) {
        <app-stage-hint class="part-hint" collapsible="settings" [title]="t().settings.howItWorks">
          @for (paragraph of paragraphs; track $index) {
            <p>{{ paragraph }}</p>
          }
        </app-stage-hint>
      }
    </app-side-panel>
    <app-sheet>
      <router-outlet />
    </app-sheet>
  `,
  styles: `
    /* Below the cards of the side panel, at its foot; under 900px a plain line under the parts. */
    .part-hint {
      order: 1;
      margin-top: 8px;
    }
    .part-hint p {
      margin: 0;
    }
    @media (max-width: 899px) {
      .part-hint {
        margin-top: 4px;
      }
      .part-hint ::ng-deep .card {
        padding: 0 4px;
        border: 0;
        background: none;
      }
      .part-hint ::ng-deep .toggle {
        min-height: 40px;
      }
      .part-hint ::ng-deep .body {
        margin: 0 0 8px;
      }
    }
  `,
  host: { class: 'screen' },
})
export class SettingsPage {
  private readonly router = inject(Router);
  private readonly path = injectPath();

  private readonly pipeline = inject(PipelineStore);
  protected readonly t = inject(I18n).t;

  /** Proposals and Places carry how many of them wait for the user. */
  protected readonly parts = computed<readonly (ScreenNavItem | ScreenNavLabel)[]>(() => {
    const t = this.t().settings;
    return [
      { id: 'proposals', name: t.parts.proposals, count: this.pipeline.proposalsWaiting() || null },
      { label: t.search },
      { id: 'criteria', name: t.parts.criteria },
      { id: 'sources', name: t.parts.sources },
      { id: 'title-rules', name: t.parts.titleRules },
      { id: 'schedule', name: t.parts.schedule },
      { label: t.data },
      { id: 'places', name: t.parts.places, count: this.pipeline.placesWaiting() || null },
      { id: 'export', name: t.parts.export },
      { label: t.general },
      { id: 'ai', name: t.parts.ai },
      { id: 'language', name: t.parts.language },
    ];
  });
  protected readonly part = computed(() => this.path()[1] ?? 'criteria');
  /** How the open part works, in paragraphs; none for a part with nothing to explain. */
  protected readonly hint = computed<readonly string[] | null>(() => {
    const t = this.t().settings;
    const title = t.titleRules;
    switch (this.part()) {
      case 'proposals':
        return [t.hints.proposals];
      case 'criteria':
        return [t.hints.criteria];
      case 'sources':
        return [t.hints.sources];
      case 'title-rules':
        return [
          title.lead,
          `${title.ruleStart} ${title.pass} ${title.ruleNone} ${title.fail}${title.ruleWord} ${title.overrides} ${title.ruleEnd}`,
        ];
      case 'schedule':
        return [t.hints.schedule];
      case 'places':
        return [t.hints.places];
      case 'ai':
        return [t.aiPlan.hint, t.aiPlan.hintAgent];
      default:
        return null;
    }
  });

  protected open(part: string): void {
    void this.router.navigate(['/settings', part]);
  }
}
