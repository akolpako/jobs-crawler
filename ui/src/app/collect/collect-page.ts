import { Component, computed, forwardRef, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { lastAnswer } from '../api/last-answer';
import { injectPath } from '../routing/current-url';
import { shownOnce } from '../shared/shown-once';
import { ScreenNav } from '../shared/screen-nav/screen-nav';
import { SideCard } from '../shared/side-card/side-card';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { StatusIcon } from '../shared/status-icon/status-icon';
import { Tip } from '../shared/tip/tip';
import { latestEnd } from './launches';
import { scheduleWords } from './schedule-words';
import { sourcesToday } from './source-today';
import { SideReads } from './side-reads';
import { I18n } from '../i18n/i18n';

/**
 * The Collect stage: runs of the collector, the raw vacancies it found and the pairs of duplicates it decided on. The
 * side panel holds the sources today, as Digest shows them, and the schedule folded to its next run; the schedule is
 * changed in Settings.
 */
@Component({
  selector: 'app-collect-page',
  imports: [RouterOutlet, RouterLink, SidePanel, ScreenNav, StageHint, SideCard, StatusIcon, Tip],
  providers: [{ provide: SideReads, useExisting: forwardRef(() => CollectPage) }],
  template: `
    <app-side-panel [title]="t().screens.collect">
      <app-screen-nav
        [label]="t().screens.collect"
        [entries]="views()"
        [selected]="view()"
        (picked)="open($event)"
      />
      @if (ready() && today().length > 0) {
        <app-side-card cards [title]="t().digest.sourcesToday" [note]="t().collect.side.unit">
          <ul class="today">
            @for (source of today(); track source.id) {
              <li>
                <app-status-icon [kind]="source.status" [label]="source.label" reach />
                <span class="name">{{ source.name }}</span>
                <span
                  class="use"
                  [class.full]="source.used >= source.limit"
                  [appTip]="
                    t().collect.side.usage(source.used, source.limit, source.status === 'run')
                  "
                  tipReach
                  >{{ source.used }} / {{ source.limit }}</span
                >
                @if (source.note) {
                  <span class="src-note">{{ source.note }}</span>
                }
              </li>
            }
          </ul>
        </app-side-card>
      }
      @if (ready()) {
        <app-stage-hint cards collapsible="collect" [title]="scheduleTitle()">
          @if (schedule(); as words) {
            @if (serverOff()) {
              <p class="server-off">{{ t().collect.schedule.serverOff }}</p>
            } @else if (scheduleOn()) {
              <p>{{ t().collect.schedule.runsLine(words.runs) }}</p>
              <p>{{ t().collect.schedule.catchUp }}</p>
            }
            <p>
              <a routerLink="/settings/schedule">{{ t().collect.schedule.change }}</a>
            </p>
          } @else {
            <p>{{ t().collect.schedule.unknown }}</p>
          }
        </app-stage-hint>
      }
    </app-side-panel>
    <router-outlet />
  `,
  host: { class: 'screen' },
  styles: `
    p {
      margin: 0;
    }
    .server-off {
      overflow-wrap: anywhere;
    }
    .today {
      display: grid;
      gap: 8px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .today li {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 8px;
      align-items: center;
    }
    .use {
      font-variant-numeric: tabular-nums;
      white-space: nowrap;
    }
    .use.full {
      color: var(--minus);
    }
    .src-note {
      grid-column: 2 / -1;
      color: var(--muted);
      font-size: var(--t-meta);
    }
  `,
})
export class CollectPage implements SideReads {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  private readonly path = injectPath();
  private readonly i18n = inject(I18n);

  protected readonly t = this.i18n.t;

  protected readonly views = computed(() => [
    { id: 'runs', name: this.t().titles.runs },
    { id: 'raw', name: this.t().titles.raw },
    { id: 'duplicates', name: this.t().titles.duplicates },
  ]);
  protected readonly view = computed(() => this.path()[1] ?? 'runs');

  private readonly sources = this.api.sources();
  private readonly settings = this.api.settings();
  private readonly launches = this.api.launches(() => 0);
  readonly sideReads = [this.sources, this.settings, this.launches];
  /** The card keeps its numbers while they are read again, and when that read fails. */
  private readonly sourcesRead = lastAnswer(this.sources);
  private readonly launchesRead = lastAnswer(this.launches);

  /** The side shows once its reads answer, so its cards do not push each other in. */
  protected readonly ready = shownOnce(() =>
    [this.sources, this.settings, this.launches].every(answered),
  );

  protected readonly today = computed(() =>
    sourcesToday(
      { t: this.t(), f: this.i18n.formats() },
      this.sourcesRead() ?? [],
      this.launchesRead()?.items ?? [],
      new Date(),
    ),
  );

  protected readonly schedule = computed(() =>
    this.settings.hasValue()
      ? scheduleWords(this.t().collect.schedule, this.settings.value().schedule, new Date())
      : null,
  );
  protected readonly scheduleOn = computed(
    () => this.settings.hasValue() && this.settings.value().schedule.enabled,
  );
  /** This server starts no collection on its own, whatever the settings say. */
  protected readonly serverOff = computed(
    () => this.settings.hasValue() && !this.settings.value().scheduleRuns,
  );
  /** `Next run tomorrow 06:00` while the schedule is on and the server runs it; else who has it off. */
  protected readonly scheduleTitle = computed(() => {
    const w = this.t().collect.schedule;
    const words = this.schedule();
    if (words === null) return w.title;
    if (this.serverOff()) return w.serverOffTitle;
    if (!this.scheduleOn()) return w.offTitle;
    return words.next ? w.nextTitle(words.next) : w.title;
  });

  runEnded(at: number): void {
    const read = this.launchesRead();
    if (!read || at <= latestEnd(read.items)) return;
    this.sources.reload();
    this.launches.reload();
  }

  protected open(view: string): void {
    void this.router.navigate(['/collect', view]);
  }
}

/** A read that has its value or has failed. */
function answered(read: { hasValue(): boolean; error(): unknown }): boolean {
  return read.hasValue() || read.error() !== undefined;
}
