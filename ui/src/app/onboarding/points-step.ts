import { Component, computed, inject } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { OnboardingAnswers } from './onboarding-answers';
import { PointRow } from './point-row';
import { band, liveScore, ownPoint, Point, pointShort, pointText, Side } from './points';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';

/**
 * Page 6: pluses and minuses, one list under the other, and the live score of two invented vacancies counted as the
 * server counts it. A switch or a weight rewrites the two rows of the score in place.
 */
@Component({
  selector: 'app-points-step',
  imports: [PointRow, StepIcon, StepMore],
  template: `
    <header class="head">
      <app-step-icon [page]="6" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body split">
      <div class="lists">
        @for (list of lists(); track list.side) {
          <section [attr.aria-labelledby]="'h-' + list.side">
            <div class="list-h">
              <h2 [id]="'h-' + list.side" [class]="list.side">{{ list.title }}</h2>
              <span class="lbl" aria-hidden="true">{{ w().weight }}</span>
            </div>
            <div class="list">
              @for (row of list.rows; track $index) {
                <app-point-row
                  [point]="row.point"
                  [side]="list.side"
                  [text]="row.text"
                  [short]="row.short"
                  (changed)="change(list.side, $index, $event)"
                />
              }
            </div>
            <button type="button" class="btn" (click)="add(list.side)">{{ w().add }}</button>
          </section>
        }
      </div>
      <div class="live aside" aria-live="polite">
        @if (score(); as rows) {
          @for (row of rows; track $index) {
            <p>
              <span>{{ row.what }}</span>
              <b class="rank" [class]="row.band">{{ row.score }}</b>
            </p>
          }
        } @else {
          <p class="none">{{ w().noScore }}</p>
        }
      </div>
      <details class="notes">
        <summary>{{ w().notes }}</summary>
        <textarea
          class="field"
          [value]="answers.notes()"
          [attr.aria-label]="w().notes"
          (input)="answers.setNotes(value($event))"
        ></textarea>
      </details>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .lists {
      display: flex;
      flex-direction: column;
      gap: 24px;
    }
    .list-h {
      display: flex;
      align-items: baseline;
      justify-content: space-between;
      padding-bottom: 8px;
    }
    .list-h h2 {
      margin: 0;
      font-size: var(--t-head);
      font-weight: 500;
    }
    h2.plus {
      color: var(--plus);
    }
    h2.minus {
      color: var(--minus);
    }
    .list-h .lbl {
      width: 98px;
      color: var(--muted);
      font-size: var(--t-meta);
      text-align: center;
    }
    .list {
      margin-bottom: 12px;
      border-bottom: 1px solid var(--line);
    }
    section > .btn {
      min-height: 32px;
    }
    .live {
      display: flex;
      flex-direction: column;
      gap: 4px;
      min-height: 80px;
      padding: 12px 16px;
      border-radius: var(--r-l);
      background: var(--panel-2);
      font-size: var(--t-body);
    }
    .live p {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 16px;
      min-height: 24px;
      margin: 0;
    }
    .live p span {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .rank {
      flex: none;
      min-width: 40px;
      padding: 0 8px;
      border-radius: var(--r-m);
      border: 1px solid var(--line-strong);
      color: var(--text);
      font: 500 var(--t-meta) / 22px var(--font-num);
      font-variant-numeric: tabular-nums;
      text-align: center;
    }
    .rank.green {
      border-color: transparent;
      background: var(--plus-soft);
      color: var(--plus);
    }
    .rank.yellow {
      border-color: transparent;
      background: var(--yellow-soft);
      color: var(--yellow);
    }
    .live p.none {
      display: block;
      color: var(--red);
    }
    .notes summary {
      font-weight: 500;
      cursor: pointer;
    }
    .notes textarea {
      width: 100%;
      min-height: 72px;
      margin-top: 8px;
      border-color: var(--edge);
      resize: vertical;
    }
    @media (min-width: 1280px) {
      .live {
        gap: 0;
        min-height: 120px;
        padding: 4px 16px;
      }
      .live p {
        min-height: 56px;
      }
      .live p + p {
        border-top: 1px solid var(--line);
      }
      .live p span {
        white-space: normal;
      }
      .live p.none {
        padding: 12px 0;
      }
    }
    @media (max-width: 899px) {
      section > .btn,
      .notes summary {
        min-height: 40px;
      }
      .notes summary {
        display: flex;
        align-items: center;
      }
      /* Room for two lines, so a switch that rewrites a label moves nothing. */
      .live p {
        min-height: 3em;
      }
      .live p span {
        white-space: normal;
      }
    }
    @media (max-width: 640px) {
      .list-h .lbl {
        display: none;
      }
    }
  `,
})
export class PointsStep {
  private readonly t = inject(I18n).t;
  protected readonly answers = inject(OnboardingAnswers);
  protected readonly w = computed(() => this.t().onboarding.points);

  protected readonly lists = computed(() => {
    const w = this.w();
    const points = this.answers.points();
    const tech = this.answers.tech();
    const rows = (list: readonly Point[]) =>
      list.map((point) => ({
        point,
        text: pointText(point, w, tech),
        short: pointShort(point, w),
      }));
    return [
      { side: 'plus' as const, title: w.plus, rows: rows(points.plus) },
      { side: 'minus' as const, title: w.minus, rows: rows(points.minus) },
    ];
  });
  protected readonly score = computed(() =>
    liveScore(this.answers.points(), this.w())?.map((row) => ({ ...row, band: band(row.score) })),
  );

  protected value(event: Event): string {
    return (event.target as HTMLTextAreaElement).value;
  }

  protected change(side: Side, at: number, change: Partial<Point>): void {
    const points = this.answers.points();
    this.answers.setPoints({
      ...points,
      [side]: points[side].map((p, i) => (i === at ? { ...p, ...change } : p)),
    });
  }

  protected add(side: Side): void {
    const points = this.answers.points();
    this.answers.setPoints({ ...points, [side]: [...points[side], ownPoint()] });
  }
}
