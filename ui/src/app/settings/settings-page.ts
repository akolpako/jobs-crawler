import { Component, computed, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { injectPath } from '../routing/current-url';
import { PipelineStore } from '../pipeline/pipeline-store';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';

/**
 * Settings with a part per item: the agent's proposals first, next to what they change; what the search uses, then
 * the data it grows and its export and import.
 */
@Component({
  selector: 'app-settings-page',
  imports: [RouterOutlet, SidePanel, ScreenNav, Sheet],
  template: `
    <app-side-panel title="Settings">
      <app-screen-nav
        label="Settings"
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

  /** Proposals and Places carry how many of them wait for the user. */
  protected readonly parts = computed<readonly (ScreenNavItem | ScreenNavLabel)[]>(() => [
    { id: 'proposals', name: 'Proposals', count: this.pipeline.proposalsWaiting() || null },
    { label: 'Search' },
    { id: 'criteria', name: 'Criteria' },
    { id: 'sources', name: 'Sources' },
    { id: 'title-rules', name: 'Title filter' },
    { id: 'schedule', name: 'Schedule' },
    { label: 'Data' },
    { id: 'places', name: 'Places', count: this.pipeline.placesWaiting() || null },
    { id: 'export', name: 'Export / import' },
  ]);
  protected readonly part = computed(() => this.path()[1] ?? 'criteria');

  protected open(part: string): void {
    void this.router.navigate(['/settings', part]);
  }
}
