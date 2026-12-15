import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { form, FormField, maxLength } from '@angular/forms/signals';
import { Application, ApplicationFile } from '../../api/application';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { DayField } from '../../shared/day-field/day-field';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { WriteControl } from '../../shared/writes';
import { appliedDay } from '../applied-view';
import { I18n } from '../../i18n/i18n';

/** The longest channel or salary the server takes. */
const TEXT_LIMIT = 100;

const FILE_KINDS = ['cv', 'letter', 'other'] as const satisfies readonly ApplicationFile['kind'][];

interface RegistrationDraft {
  readonly company: string;
  readonly role: string;
  readonly link: string;
  /** ISO day. */
  readonly appliedAt: string;
  readonly channel: string;
  readonly salary: string;
  readonly notePath: string;
}

/** From the root of a disk: `/…` or a drive letter (`C:\…`, `C:/…`); `~/…` is not full. */
export function isFullPath(path: string): boolean {
  return /^(\/|[A-Za-z]:[\\/])/.test(path);
}

/** A file of the form; the row stays while its path is empty. */
interface FileRow {
  readonly kind: ApplicationFile['kind'];
  readonly path: string;
}

/**
 * The registration of an application sent outside the pipeline, modal and on the whole screen under 600px: company
 * and role, the posting link, the day applied (today by default, no later), channel, salary, and folded the note path
 * and the files. A new application closes it (`registered`). One stored already, which the server answers with 200
 * and leaves unchanged, is named in the dialog with Show it (`shown`). A refusal is the server's sentence in it.
 */
@Component({
  selector: 'app-register-dialog',
  imports: [FormField, StatusIcon, DayField, WriteControl],
  templateUrl: './register-dialog.html',
  styleUrl: './register-dialog.css',
})
export class RegisterDialog {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  /** The ISO day of today in the zone of the pipeline. */
  readonly today = input.required<string>();
  /** A new application is stored. */
  readonly registered = output<Application>();
  /** Asks to show the application stored already. */
  readonly shown = output<Application>();
  readonly closed = output();

  protected readonly kinds = FILE_KINDS;
  protected readonly draft = signal<RegistrationDraft>({
    company: '',
    role: '',
    link: '',
    appliedAt: '',
    channel: '',
    salary: '',
    notePath: '',
  });
  protected readonly registration = form(this.draft, (path) => {
    maxLength(path.channel, TEXT_LIMIT);
    maxLength(path.salary, TEXT_LIMIT);
  });
  protected readonly files = signal<readonly FileRow[]>([{ kind: 'cv', path: '' }]);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  /** The application the server had stored already; `null` before such an answer. */
  protected readonly existing = signal<Application | null>(null);
  protected readonly existingDay = computed(() => {
    const found = this.existing();
    return found ? appliedDay(this.i18n.formats(), found.appliedAt, this.today()) : '';
  });
  protected readonly ready = computed(() => {
    const { company, role, appliedAt } = this.draft();
    return company.trim() !== '' && role.trim() !== '' && appliedAt !== '';
  });

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly company = viewChild.required<ElementRef<HTMLInputElement>>('company');
  private readonly showIt = viewChild<ElementRef<HTMLButtonElement>>('showIt');

  constructor() {
    const before = inject(DOCUMENT).activeElement;
    afterNextRender(() => {
      this.draft.update((draft) => ({ ...draft, appliedAt: this.today() }));
      const dialog = this.dialog().nativeElement;
      // jsdom has no modal dialogs; the attribute shows it there all the same.
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
      this.company().nativeElement.focus();
    });
    inject(DestroyRef).onDestroy(() => {
      if (before instanceof HTMLElement && before.isConnected) before.focus();
    });
  }

  protected cancel(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }

  protected setSent(appliedAt: string): void {
    this.draft.update((draft) => ({ ...draft, appliedAt }));
  }

  protected addFile(): void {
    this.files.update((files) => [...files, { kind: 'other', path: '' }]);
  }

  protected removeFile(at: number): void {
    this.files.update((files) => files.filter((_, n) => n !== at));
  }

  protected setKind(at: number, value: string): void {
    const kind = FILE_KINDS.find((option) => option === value);
    if (!kind) return;
    this.files.update((files) => files.map((file, n) => (n === at ? { ...file, kind } : file)));
  }

  protected setPath(at: number, path: string): void {
    this.files.update((files) => files.map((file, n) => (n === at ? { ...file, path } : file)));
  }

  protected async send(event: Event): Promise<void> {
    event.preventDefault();
    if (!this.ready() || this.busy()) return;
    const relative = this.relativePath();
    if (relative !== null) {
      this.error.set(this.t().applied.register.notFullPath(relative));
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const answer = await this.api.registerApplication(this.body());
      if (answer.created) {
        this.registered.emit(answer.application);
        return;
      }
      this.existing.set(answer.application);
      queueMicrotask(() => this.showIt()?.nativeElement.focus());
    } catch (error) {
      this.error.set(problemMessage(error, this.t().problem));
    } finally {
      this.busy.set(false);
    }
  }

  protected show(): void {
    const found = this.existing();
    if (found) this.shown.emit(found);
  }

  /** The first path the user gave that is not full; the server stores paths as they come and never opens them. */
  private relativePath(): string | null {
    const paths = [this.draft().notePath, ...this.files().map((file) => file.path)]
      .map((path) => path.trim())
      .filter((path) => path !== '');
    return paths.find((path) => !isFullPath(path)) ?? null;
  }

  private body() {
    const draft = this.draft();
    const files: ApplicationFile[] = this.files()
      .filter((file) => file.path.trim() !== '')
      .map((file) => ({ kind: file.kind, path: file.path.trim() }));
    return {
      company: draft.company.trim(),
      role: draft.role.trim(),
      link: draft.link.trim() || null,
      appliedAt: draft.appliedAt,
      channel: draft.channel.trim() || null,
      salary: draft.salary.trim() || null,
      notePath: draft.notePath.trim() || null,
      files,
    };
  }
}
