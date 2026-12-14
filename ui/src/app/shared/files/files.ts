import {
  booleanAttribute,
  Component,
  DestroyRef,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

export interface FileRef {
  /** What the file is, such as `CV` or `Letter`. */
  readonly kind: string;
  /** Full path on the user's computer, as saved with the application. */
  readonly path: string;
}

/** How long "Copied" stays on a path. */
export const COPIED_MS = 1200;

/**
 * Files of an application as full paths. The app stores them as strings, never opens them and knows nothing about
 * where they point: a click copies the path.
 */
@Component({
  selector: 'app-files',
  imports: [Tip],
  template: `
    <ul class="files">
      @for (file of files(); track file.path) {
        <li>
          <span class="kind">{{ file.kind }}</span>
          <button
            type="button"
            class="mono path"
            [class.copied]="copied() === file.path"
            [attr.data-copied]="t().shared.files.copied"
            [appTip]="names() ? t().shared.files.copyPath(file.path) : t().shared.files.copy"
            (click)="copy(file.path)"
          >
            {{ names() ? fileName(file.path) : file.path }}
          </button>
        </li>
      }
    </ul>
    <span class="sr-only" aria-live="polite">{{ copied() ? t().shared.files.copied : '' }}</span>
  `,
  styles: `
    .files {
      display: grid;
      gap: 6px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    li {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr);
      gap: 8px;
      align-items: baseline;
      font-size: var(--t-body);
    }
    .kind {
      color: var(--muted);
      min-width: 48px;
    }
    .path {
      position: relative;
      display: block;
      width: 100%;
      text-align: left;
      cursor: copy;
      overflow-wrap: anywhere;
      color: inherit;
    }
    .path:hover {
      border-color: var(--accent-line);
    }
    .copied::after {
      content: attr(data-copied);
      position: absolute;
      right: 4px;
      top: 50%;
      translate: 0 -50%;
      padding: 0 6px;
      border-radius: var(--r-s);
      background: var(--btn);
      color: #fff;
      font: 500 var(--t-meta) / 18px var(--font-ui);
    }
  `,
})
export class Files {
  protected readonly t = inject(I18n).t;
  readonly files = input.required<readonly FileRef[]>();
  /** Only the name of each file, the whole path in its bubble. */
  readonly names = input(false, { transform: booleanAttribute });
  /** The path just copied. */
  readonly pathCopied = output<string>();

  protected readonly copied = signal<string | null>(null);
  private timer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  /** `CV_Mira.pdf` of `/Users/mira/Jobs/CV_Mira.pdf` or `C:\\Jobs\\CV_Mira.pdf`. */
  protected fileName(path: string): string {
    return path.split(/[\\/]/).filter(Boolean).at(-1) ?? path;
  }

  protected copy(path: string): void {
    navigator.clipboard?.writeText(path).catch(() => undefined);
    this.copied.set(path);
    this.pathCopied.emit(path);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.copied.set(null), COPIED_MS);
  }
}
