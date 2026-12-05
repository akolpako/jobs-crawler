import { Component, computed, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { injectPath } from '../routing/current-url';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';

/**
 * Settings with a part per item: the agent's proposals first, next to what they change; what the search uses, then
 * the data it grows and its export and import; the AI of this machine and the language last.
 */
@Component({
  selector: 'app-settings-page',
  imports: [RouterOutlet, SidePanel, ScreenNav, Sheet],
  template: `
    <app-side-panel [title]="t().settings.title">
      <app-screen-nav
        [label]="t().settings.title"
        [entries]="parts()"
        [selected]="part()"
        (picked)="open($event)"
      />
    </app-side-panel>
    <app-sheet>
      <router-outlet />
    </app-sheet>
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

  protected open(part: string): void {
    void this.router.navigate(['/settings', part]);
  }
}
