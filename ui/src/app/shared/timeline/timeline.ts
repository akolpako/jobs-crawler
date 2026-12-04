import { Component, computed, inject, input } from '@angular/core';
import { Pill, PillTone } from '../pill/pill';
import { I18n } from '../../i18n/i18n';

export interface TimelineEvent {
  /** ISO date or instant. */
  readonly date: string;
  /** A short status, such as `interview`; none when absent. */
  readonly status?: string;
  readonly text: string;
  /** In the `events` layout: a status change (its status as a tag, a filled dot), a note or the day it began. */
  readonly kind?: 'status' | 'note' | 'sent';
  /** The day as shown, such as `6 Nov`; the date formatted when absent. */
  readonly when?: string;
  /** The tone of the status tag in the `events` layout. */
  readonly tone?: PillTone;
}

/**
 * Events newest first; the newest dot is filled. `stacked` puts the day above the event; `line` gives each event one
 * line with the time after its status: `Passed the filter, 20 Nov 13:24, agent`. `events` puts the day and the status
 * tag (or the kind in words) above the text; a status change has a filled dot, a note a hollow one and the day it
 * began a dashed one.
 */
@Component({
  selector: 'app-timeline',
  imports: [Pill],
  template: `
    <ol class="timeline" [class.events]="layout() === 'events'">
      @for (event of sorted(); track $index) {
        @if (layout() === 'events') {
          <li [class]="event.kind ?? 'note'">
            <span class="ev-head">
              <time [attr.datetime]="event.date">{{
                event.when ?? formats().date(event.date)
              }}</time>
              {{ ' ' }}
              @if (event.kind === 'status' && event.status) {
                <app-pill [text]="event.status" [tone]="event.tone ?? 'neutral'" />
              } @else {
                <span class="kind">{{ t().shared.timeline[event.kind ?? 'note'] }}</span>
              }
            </span>
            {{ ' ' }}
            @if (event.text) {
              <p>{{ event.text }}</p>
            }
          </li>
        } @else if (layout() === 'line') {
          <li>
            <b>{{ event.status }}</b>,
            <time class="inline" [attr.datetime]="event.date">{{
              formats().dayMonth(event.date) + ' ' + formats().time(event.date)
            }}</time>, {{ event.text }}
          </li>
        } @else {
          <li>
            <time [attr.datetime]="event.date">{{ formats().date(event.date) }}</time>
            @if (event.status) {
              <b>{{ event.status }}</b>.
            }
            {{ event.text }}
          </li>
        }
      }
    </ol>
  `,
  styles: `
    .timeline {
      position: relative;
      display: grid;
      gap: 14px;
      margin: 0;
      padding: 0 0 0 20px;
      list-style: none;
      font-size: var(--t-body);
    }
    .timeline::before {
      content: '';
      position: absolute;
      left: 4px;
      top: 6px;
      bottom: 6px;
      border-left: 1.5px solid var(--line-strong);
    }
    li {
      position: relative;
    }
    li::before {
      content: '';
      position: absolute;
      left: -20px;
      top: 5px;
      width: 9px;
      height: 9px;
      border-radius: 50%;
      background: var(--panel);
      border: 2px solid var(--line-strong);
    }
    li:first-child::before {
      border-color: var(--text);
      background: var(--text);
    }
    time {
      display: block;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    time.inline {
      display: inline;
      color: var(--muted);
      font-size: inherit;
    }
    b {
      font-weight: 500;
    }
    .events li::before,
    .events li:first-child::before {
      background: var(--panel);
      border-color: var(--line-strong);
    }
    .events li.status::before {
      background: var(--text);
      border-color: var(--text);
    }
    .events li.sent::before {
      border-style: dashed;
    }
    .ev-head {
      display: flex;
      align-items: center;
      gap: 8px;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .ev-head time {
      display: inline;
    }
    .events p {
      margin: 2px 0 0;
      overflow-wrap: anywhere;
    }
  `,
})
export class Timeline {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly formats = this.i18n.formats;
  readonly events = input.required<readonly TimelineEvent[]>();
  readonly layout = input<'stacked' | 'line' | 'events'>('stacked');

  protected readonly sorted = computed(() =>
    [...this.events()].sort((a, b) => Date.parse(b.date) - Date.parse(a.date)),
  );
}
