import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { Cv, CvResponse } from '../../api/cv';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { shortDay } from '../../review/review-view';
import { Confirmation } from '../../shared/confirm/confirmation';
import { FollowUpClicks } from '../../shared/follow-up-clicks';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { injectNextChange } from '../../shared/next-change';
import { Tip } from '../../shared/tip/tip';
import { WriteControl, Writes } from '../../shared/writes';
import { CvAdvicePart } from './cv-advice';
import { CvChecks } from './cv-checks';
import { CvLine } from './cv-line';
import { CvRecs, RecView } from './cv-recs';
import { firstSentence } from './cv-text';
import { CvTextDialog } from './cv-text-dialog';
import { fileSize } from '../../shared/file-size';
import { findingLine } from './cv-view';

/** How often the CV is read again while the model reads it. */
export const ADVICE_POLL_MS = 2000;

/** The targets of the writes: the file, replaced or deleted, and the call for its recommendations. */
const FILE = 'cv';
const REVIEW = 'cv-review';

/** Checks that only inform, with nothing to fix: they count as passed. */
const QUIET_CHECKS: ReadonlySet<string> = new Set(['language', 'length', 'file_size']);

/** What a change of the file met: its sentence, and whether choosing another file fixes it. */
interface Failure {
  readonly text: string;
  readonly choose: boolean;
}

/**
 * Your CV: the one file of the user with what an ATS reads of it (what passed collapsed) and the general
 * recommendations of the model; a CV without text is one problem row instead. It adds, replaces (after a question)
 * and deletes the file, opens it and shows its text as read. The page owns the read of
 * `GET /api/cv`: an upload hands its answer back by `stored`, anything else that changed the CV asks for `reload`,
 * and so does every 2 seconds of a running call. A change of the file and a start of the recommendations take no
 * second press until the CV is read again.
 */
@Component({
  selector: 'app-cv-panel',
  imports: [CvLine, CvAdvicePart, CvChecks, CvRecs, CvTextDialog, LoadProblem, Tip, WriteControl],
  templateUrl: './cv-panel.html',
  styleUrl: './cv-panel.css',
})
export class CvPanel {
  private readonly api = inject(JobsApi);
  private readonly confirmation = inject(Confirmation);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly writes = inject(Writes);
  private readonly followUps = new FollowUpClicks();
  private readonly nextChange = injectNextChange();
  protected readonly changing = computed(() => this.writes.has(FILE));
  protected readonly starting = computed(() => this.writes.has(REVIEW));

  /** `GET /api/cv` as read; `null` while it is read. */
  readonly response = input<CvResponse | null>(null);
  /** Why the read failed; `null` when it did not. */
  readonly loadError = input<string | null>(null);
  /** The answer of an upload: the CV as stored now. */
  readonly stored = output<CvResponse>();
  readonly reload = output<void>();

  /** The name of the file being read. */
  protected readonly uploading = signal<string | null>(null);
  protected readonly failure = signal<Failure | null>(null);
  /** A replace or delete met a CV changed in another tab. */
  protected readonly changed = signal(false);
  protected readonly textOpen = signal(false);
  /** The start of the recommendations met a call of another tab. */
  protected readonly busy = signal(false);
  protected readonly startError = signal<string | null>(null);
  protected readonly said = signal('');

  private readonly picker = viewChild.required<ElementRef<HTMLInputElement>>('picker');

  protected readonly quietChecks = QUIET_CHECKS;
  protected readonly cv = computed(() => this.response()?.cv ?? null);
  /** No text was read: the pages are pictures. */
  protected readonly unread = computed(
    () =>
      this.cv()?.findings.some(
        (finding) => finding.key === 'extraction' && finding.level === 'none',
      ) ?? false,
  );
  /**
   * Which provider gets a file that is chosen now: the server reviews an upload at once, unless something other than
   * the text of the stored CV stops the advice; `null` then.
   */
  protected readonly sentOnUpload = computed(() => {
    const advice = this.response()?.advice;
    if (!advice || (advice.blockedBy !== null && advice.blockedBy !== 'no_text')) return null;
    return this.t().cv.sentOnUpload(this.t().settings.ai.providers[advice.provider]);
  });
  protected readonly findings = computed(() =>
    (this.cv()?.findings ?? []).map((finding) =>
      findingLine(this.t(), this.i18n.formats(), finding),
    ),
  );
  protected readonly recs = computed((): RecView[] => {
    const w = this.t().cv;
    return (this.cv()?.review.recommendations ?? []).map((rec) => {
      const [sentence, rest] = firstSentence(rec.suggestion);
      return {
        about: w.advice.areas[rec.area] ?? rec.area,
        high: rec.priority === 'high',
        priority: w.advice.priority(w.advice.priorities[rec.priority] ?? rec.priority),
        sentence,
        quotes: rec.cvQuote.trim() ? [{ from: w.advice.fromCv, text: rec.cvQuote }] : [],
        rest: [rec.problem, rest].filter((line) => line.trim() !== ''),
      };
    });
  });
  /** `PDF · 2 pages · 184 KB · added 4 Dec`. */
  protected readonly facts = computed(() => {
    const cv = this.cv();
    return cv ? this.factsOf(cv) : '';
  });

  constructor() {
    effect((onCleanup) => {
      if (this.cv()?.review.state !== 'running') return;
      const timer = setTimeout(() => this.reload.emit(), ADVICE_POLL_MS);
      onCleanup(() => clearTimeout(timer));
    });
  }

  protected choose(): void {
    this.picker().nativeElement.click();
  }

  protected picked(): Promise<void> {
    const input = this.picker().nativeElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return Promise.resolve();
    return this.write(FILE, async () => {
      const old = this.cv();
      if (old && !(await this.askReplace(file, old))) return;
      this.followUps.started();
      await this.upload(file, old?.version ?? null);
    });
  }

  protected remove(): Promise<void> {
    return this.write(FILE, async () => {
      const cv = this.cv();
      const w = this.t().cv;
      if (!cv) return;
      const yes = await this.confirmation.ask({
        title: w.deleteTitle,
        text: w.deleteText,
        confirm: w.deleteConfirm,
      });
      if (!yes) return;
      this.followUps.started();
      this.clearNotes();
      try {
        await this.api.deleteCv(cv.version);
        this.said.set(w.deleted);
      } catch (error) {
        if (!this.refused(error)) {
          this.failure.set({ text: problemMessage(error, this.t().problem), choose: false });
        }
      }
      await this.readAgain();
    });
  }

  protected startReview(): Promise<void> {
    return this.write(REVIEW, async () => {
      this.busy.set(false);
      this.startError.set(null);
      try {
        await this.api.startCvReview();
        const provider = this.response()?.advice.provider;
        if (provider) {
          this.said.set(this.t().cv.advice.running(this.t().settings.ai.providers[provider]));
        }
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) this.busy.set(true);
        else this.startError.set(problemMessage(error, this.t().problem));
      }
      await this.readAgain();
    });
  }

  /** Runs a write unless one of the same target runs already. */
  private write(target: string, action: () => Promise<void>): Promise<void> {
    return this.writes.run(target, () => {
      this.followUps.started();
      return action();
    });
  }

  /** Asks the page to read the CV and waits until it shows the answer. */
  private readAgain(): Promise<void> {
    const shown = this.nextChange(() => this.response() ?? this.loadError());
    this.reload.emit();
    return shown;
  }

  private askReplace(file: File, old: Cv): Promise<boolean> {
    const w = this.t().cv;
    return this.confirmation.ask({
      title: w.replaceTitle,
      text: w.replaceText(file.name, old.fileName),
      confirm: w.replaceConfirm,
    });
  }

  private async upload(file: File, version: number | null): Promise<void> {
    this.clearNotes();
    this.uploading.set(file.name);
    let changedElsewhere = false;
    try {
      this.stored.emit(await this.api.uploadCv(file, version));
    } catch (error) {
      changedElsewhere = this.refused(error);
      if (!changedElsewhere) this.failure.set(this.notTaken(error, version !== null));
    } finally {
      this.uploading.set(null);
    }
    if (changedElsewhere) await this.readAgain();
  }

  /** A 409 or 404 means the CV changed in another tab, and the caller reads it again. `false` for any other error. */
  private refused(error: unknown): boolean {
    if (!(error instanceof HttpErrorResponse) || (error.status !== 409 && error.status !== 404)) {
      return false;
    }
    this.changed.set(true);
    return true;
  }

  private clearNotes(): void {
    this.failure.set(null);
    this.changed.set(false);
    this.said.set('');
  }

  /** `Not replaced: …` over a stored CV, with the way to choose another file; `Not added: …` for the first. */
  private notTaken(error: unknown, replacing: boolean): Failure {
    const w = this.t().cv;
    const message = problemMessage(error, this.t().problem);
    return replacing
      ? { text: w.notReplaced(message), choose: true }
      : { text: w.notAdded(message), choose: false };
  }

  private factsOf(cv: Cv): string {
    const w = this.t().cv;
    const f = this.i18n.formats();
    return [
      w.formats[cv.format] ?? cv.format,
      ...(cv.pages === null ? [] : [w.pages(cv.pages)]),
      fileSize(w, f, cv.size),
      w.added(shortDay(f, cv.uploadedAt)),
    ].join(' · ');
  }
}
