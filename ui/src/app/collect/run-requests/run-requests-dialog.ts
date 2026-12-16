import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  DOCUMENT,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { RunNextAttempt, RunRequests } from '../../api/run';
import { I18n } from '../../i18n/i18n';
import { focusWhenRendered } from '../../shared/focus';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { injectNextChange } from '../../shared/next-change';
import { Pager } from '../../shared/pager/pager';
import { Pill } from '../../shared/pill/pill';
import { Tip } from '../../shared/tip/tip';
import { waitLength } from '../launches';
import { askedFor, requestRow } from './request-rows';

/** How often the requests of a run that goes are read again. */
export const REQUESTS_POLL_MS = 2000;

/**
 * The requests of one collect run in a modal window, newest first, and while it goes what it waits for and for how
 * long. `Esc` and Close close it; where the focus goes then is up to the page, which may have opened it from the
 * address.
 */
@Component({
  selector: 'app-run-requests-dialog',
  imports: [LoadProblem, NgTemplateOutlet, Pager, Pill, Tip],
  templateUrl: './run-requests-dialog.html',
  styleUrl: './run-requests-dialog.css',
})
export class RunRequestsDialog {
  private readonly i18n = inject(I18n);
  private readonly injector = inject(Injector);
  private readonly document = inject(DOCUMENT);
  private readonly nextChange = injectNextChange();
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().collect.runs.requests);

  readonly runId = input.required<string>();
  /** The name of the source; `null` for a run the page does not know. */
  readonly source = input<string | null>(null);
  /** How many requests the run counted; `null` when not known. */
  readonly sent = input<number | null>(null);
  /** Close or `Esc`. */
  readonly closed = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly closeButton = viewChild.required<ElementRef<HTMLButtonElement>>('closeButton');
  private readonly list = viewChild<ElementRef<HTMLElement>>('list');

  protected readonly page = signal(0);
  private readonly read = inject(JobsApi).runRequests(() => ({
    id: this.runId(),
    page: this.page(),
  }));

  /** The last answer and failure: both stay while the next read is under way, so a poll redraws nothing. */
  private readonly kept = linkedSignal<Answer, Kept>({
    source: () => ({
      runId: this.runId(),
      found: this.read.hasValue() ? this.read.value() : undefined,
      error: this.read.error(),
      loading: this.read.isLoading(),
    }),
    computation: ({ runId, found, error, loading }, previous) => {
      const kept = previous?.value.runId === runId ? previous.value : undefined;
      return {
        runId,
        found: found ?? kept?.found,
        error: error ?? (loading ? kept?.error : undefined),
      };
    },
  });
  protected readonly shown = computed(() => this.kept().found);
  protected readonly unknown = computed(() => {
    const error = this.kept().error;
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly problem = computed(() => {
    const error = this.kept().error;
    return error === undefined ? null : problemMessage(error, this.t().problem);
  });
  protected readonly going = computed(() => this.shown()?.status === 'running');

  protected readonly title = computed(() => {
    const source = this.source();
    return source === null ? this.w().unnamed : this.w().title(source);
  });
  protected readonly rows = computed(() => {
    const words = this.t().collect;
    const formats = this.i18n.formats();
    return (this.shown()?.requests.items ?? []).map((item) => requestRow(words, formats, item));
  });
  protected readonly empty = computed(() => {
    if (this.going()) return this.w().none;
    return this.sent() === 0 ? this.w().nothingSent : this.w().notRecorded;
  });

  protected readonly next = computed(() => this.shown()?.next ?? null);
  /** That a pause goes on, how long all of it is when the run says so, and why. */
  protected readonly why = computed(() => {
    const next = this.next();
    if (next === null || this.secondsLeft() === 0) return '';
    const w = this.w();
    const seconds = next.pauseSeconds;
    const length = seconds === null ? null : waitLength(this.t().collect, seconds);
    return w.waits[next.reason](w.pauseOf(length), this.source() ?? w.site);
  });
  protected readonly attempt = computed(() => {
    const next = this.next();
    if (next === null || this.secondsLeft() === 0) return '';
    return this.w().attemptAt(next.attempt, this.i18n.formats().clock(next.at));
  });
  protected readonly askedNext = computed(() => {
    const next = this.next();
    return next === null ? null : askedFor(this.w(), next);
  });

  /**
   * When the next attempt goes, on the clock of this window that only counts on: the seconds come from the server. A
   * later answer about the same attempt may bring the moment closer but not push it away, so the count never goes up.
   */
  private readonly due = linkedSignal<RunNextAttempt | null, Due | null>({
    source: () => this.next(),
    computation: (next, previous) => {
      if (next === null) return null;
      const told = performance.now() + next.secondsLeft * 1000;
      const before = previous?.value?.at === next.at ? previous.value.moment : told;
      return { at: next.at, moment: Math.min(told, before) };
    },
  });
  private readonly tick = signal(0);
  private readonly msLeft = computed(() => {
    this.tick();
    const due = this.due();
    return due === null ? 0 : Math.max(0, due.moment - performance.now());
  });
  /** Rounded to milliseconds first: a float remainder would show a second more than the whole pause. */
  protected readonly secondsLeft = computed(() => Math.ceil(Math.round(this.msLeft()) / 1000));
  protected readonly left = computed(() =>
    this.w().left(waitLength(this.t().collect, this.secondsLeft())),
  );

  constructor() {
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      // jsdom has no modal dialogs; the attribute shows it there all the same.
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
      this.closeButton().nativeElement.focus();
    });
    effect((onCleanup) => {
      if (!this.going() || this.unknown() || this.read.isLoading()) return; // again after every answer
      const timer = setTimeout(() => this.read.reload(), REQUESTS_POLL_MS);
      onCleanup(() => clearTimeout(timer));
    });
    effect((onCleanup) => {
      const left = this.msLeft();
      if (left === 0) return;
      const timer = setTimeout(() => this.tick.update((n) => n + 1), left % 1000 || 1000);
      onCleanup(() => clearTimeout(timer));
    });
    effect(() => {
      this.rows();
      untracked(() => this.keepPlace());
    });
  }

  /** New requests come in above the row being read: it stays where it is, unless the list stands at its top. */
  private keepPlace(): void {
    const list = this.list()?.nativeElement;
    if (!list || list.scrollTop === 0) return;
    const row = [...list.querySelectorAll('li')].find(
      (each) => each.offsetTop + each.offsetHeight > list.scrollTop,
    );
    if (!row) return;
    const before = row.offsetTop;
    afterNextRender(
      () => {
        if (row.isConnected) list.scrollTop += row.offsetTop - before;
      },
      { injector: this.injector },
    );
  }

  /** The list takes the focus: the button pressed goes inactive on the first and the last page. */
  protected goTo(page: number): void {
    if (page === this.page()) this.read.reload();
    this.page.set(page);
    const list = this.list()?.nativeElement;
    if (!list) return;
    list.scrollTop = 0;
    list.focus();
  }

  protected retry(): void {
    const answered = this.nextChange(() => this.problem());
    this.read.reload();
    void answered.then(() =>
      focusWhenRendered(this.injector, () =>
        this.document.activeElement === this.document.body
          ? this.closeButton().nativeElement
          : null,
      ),
    );
  }

  protected close(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}

/** What the read of the requests says now. */
interface Answer {
  readonly runId: string;
  readonly found: RunRequests | undefined;
  readonly error: unknown;
  readonly loading: boolean;
}

/** What stays on screen of it. */
type Kept = Omit<Answer, 'loading'>;

interface Due {
  /** Names the attempt. */
  readonly at: string;
  readonly moment: number;
}
