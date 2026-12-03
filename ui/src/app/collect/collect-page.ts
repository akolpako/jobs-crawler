import { Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { injectPath } from '../routing/current-url';
import { ScreenNav } from '../shared/screen-nav/screen-nav';
import { SideCard } from '../shared/side-card/side-card';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { Usage } from '../shared/usage/usage';
import { scheduleWords } from './schedule-words';

/**
 * The Collect stage: runs of the collector, the raw vacancies it found and the pairs of duplicates it decided on. The side panel holds the schedule and
 * the requests of each source today; the schedule is changed in Settings.
 */
@Component({
  selector: 'app-collect-page',
  imports: [RouterOutlet, RouterLink, SidePanel, ScreenNav, StageHint, SideCard, Usage],
  template: `
    <app-side-panel title="Collect">
      <app-screen-nav
        label="Collect"
        [entries]="views"
        [selected]="view()"
        (picked)="open($event)"
      />
      <app-stage-hint cards title="Schedule" [note]="scheduleNote()">
        @if (schedule(); as words) {
          @if (scheduleNote() === 'on') {
            <p>
              Runs <b>{{ words.runs }}</b>.
            </p>
            @if (words.next) {
              <p>
                Next run <b>{{ words.next }}</b>.
              </p>
            }
            <p>Starts on its own after a day without a run.</p>
          } @else {
            <p>Off: collections start only with the play button in the strip.</p>
          }
          <p><a routerLink="/settings/schedule">Change in Settings</a></p>
        } @else {
          <p>Start a collection with the play button in the strip.</p>
        }
      </app-stage-hint>
      @if (sources.value().length > 0) {
        <app-side-card cards title="Requests today" note="resets at midnight">
          <ul class="usage">
            @for (source of usage(); track source.id) {
              <li>
                <span>{{ source.name }}</span>
                <app-usage [used]="source.used" [limit]="source.limit" />
              </li>
            }
          </ul>
        </app-side-card>
      }
    </app-side-panel>
    <router-outlet />
  `,
  host: { class: 'screen' },
  styles: `
    p {
      margin: 0;
    }
    .usage {
      display: grid;
      gap: 8px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .usage li {
      display: flex;
      justify-content: space-between;
      gap: 8px;
    }
  `,
})
export class CollectPage {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  private readonly path = injectPath();

  protected readonly views = [
    { id: 'runs', name: 'Runs' },
    { id: 'raw', name: 'Raw vacancies' },
    { id: 'duplicates', name: 'Duplicates' },
  ];
  protected readonly view = computed(() => this.path()[1] ?? 'runs');

  protected readonly sources = this.api.sources();
  private readonly settings = this.api.settings();

  protected readonly schedule = computed(() =>
    this.settings.hasValue() ? scheduleWords(this.settings.value().schedule, new Date()) : null,
  );
  protected readonly scheduleNote = computed(() => {
    if (!this.settings.hasValue()) return undefined;
    return this.settings.value().schedule.enabled ? 'on' : 'off';
  });
  protected readonly usage = computed(() =>
    this.sources
      .value()
      .filter((source) => source.enabled && source.adapter)
      .map((source) => ({
        id: source.id,
        name: source.badge?.name ?? source.id,
        used: source.requestsToday,
        limit: source.limits.requestsPerDay,
      })),
  );

  protected open(view: string): void {
    void this.router.navigate(['/collect', view]);
  }
}
