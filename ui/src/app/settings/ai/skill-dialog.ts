import {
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
import { I18n } from '../../i18n/i18n';
import { modal } from './modal';

type System = 'unix' | 'windows';

/** The command that connects Claude Code to the server the page is read from. */
export function connectCommand(origin: string | undefined): string {
  return `claude mcp add --transport http --scope user jobs ${origin}/mcp`;
}

/** The commands of `docs/skill.md`, run in the folder of the repository. */
const INSTALL: Readonly<Record<System, string>> = {
  unix: [
    'mkdir -p ~/.claude/skills ~/.claude/agents',
    'ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs',
    'ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/',
  ].join('\n'),
  windows: [
    'New-Item -ItemType Directory -Force "$HOME\\.claude\\skills", "$HOME\\.claude\\agents" | Out-Null',
    'Remove-Item -Recurse -Force "$HOME\\.claude\\skills\\jobs" -ErrorAction SilentlyContinue',
    'Copy-Item -Recurse claude\\skills\\jobs "$HOME\\.claude\\skills\\jobs"',
    'Copy-Item claude\\agents\\jobs-*.md "$HOME\\.claude\\agents\\"',
  ].join('\n'),
};

const COPIED_MS = 1200;

/** How to connect Claude Code to this server, install the `/jobs` skill and use it; nothing here is stored. */
@Component({
  selector: 'app-skill-dialog',
  template: `
    <!-- eslint-disable-next-line @angular-eslint/template/interactive-supports-focus -- Esc comes from the focused control inside -->
    <dialog
      #dialog
      class="wide"
      aria-modal="true"
      aria-labelledby="skill-title"
      (cancel)="close($event)"
      (keydown.escape)="close($event)"
    >
      <h2 id="skill-title">{{ lastUsed() ? t().settings.aiPlan.skill : w().setUp }}</h2>
      <p class="fine">{{ w().lead }}</p>
      <ol>
        <li>
          <span>{{ w().server }}</span>
          <div class="cmd">
            <pre tabindex="0" [attr.aria-label]="w().server">{{ connect }}</pre>
            <button
              type="button"
              class="btn"
              [attr.aria-label]="copied() === 'connect' ? null : w().copyWhat(w().server)"
              (click)="copy('connect', connect)"
            >
              {{ copied() === 'connect' ? w().copied : w().copy }}
            </button>
          </div>
        </li>
        <li>
          <span>{{ w().install }}</span>
          <div class="seg" role="group" [attr.aria-label]="w().system">
            @for (item of systems; track item.system) {
              <button
                type="button"
                [attr.aria-pressed]="system() === item.system"
                (click)="system.set(item.system)"
              >
                {{ item.name }}
              </button>
            }
          </div>
          <div class="cmd">
            <pre tabindex="0" [attr.aria-label]="w().install">{{ install() }}</pre>
            <button
              type="button"
              class="btn"
              [attr.aria-label]="copied() === 'install' ? null : w().copyWhat(w().install)"
              (click)="copy('install', install())"
            >
              {{ copied() === 'install' ? w().copied : w().copy }}
            </button>
          </div>
        </li>
        <li>
          <span>{{ w().use }}</span>
          <dl class="uses">
            @for (use of uses(); track use.command) {
              <dt>
                <code>{{ use.command }}</code>
              </dt>
              <dd>{{ use.what }}</dd>
            }
          </dl>
          <p class="fine">
            {{ w().modelsBefore }} <code>{{ agents }}</code>{{ w().modelsAfter }}
          </p>
        </li>
      </ol>
      <p class="fine">
        @if (lastUsed(); as at) {
          {{ w().connected(at) }}
        } @else {
          {{ w().notConnected }}
        }
      </p>
      <div class="foot">
        <button #closeButton type="button" class="btn primary" (click)="closed.emit()">
          {{ w().close }}
        </button>
      </div>
    </dialog>
  `,
  styleUrls: ['./dialog.css', './seg.css'],
  styles: `
    ol {
      margin: 0;
      padding: 0;
      list-style: none;
      counter-reset: step;
    }
    li {
      position: relative;
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      justify-items: start;
      gap: 8px;
      margin-top: 16px;
      padding-left: 32px;
      line-height: 1.5;
      counter-increment: step;
    }
    li::before {
      position: absolute;
      top: 0;
      left: 0;
      width: 21px;
      height: 21px;
      border: 1px solid var(--line-strong);
      border-radius: 50%;
      color: var(--muted);
      font-size: var(--t-meta);
      line-height: 19px;
      text-align: center;
      content: counter(step);
    }
    .cmd {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: start;
      gap: 8px;
      width: 100%;
      padding: 8px 8px 8px 12px;
      border: 1px solid var(--line);
      border-radius: var(--r-m);
      background: var(--panel-2);
    }
    pre {
      margin: 0;
      font: var(--t-meta) / 1.6 var(--font-num);
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    .uses {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr);
      gap: 4px 16px;
      margin: 0;
    }
    dd {
      margin: 0;
      color: var(--muted);
    }
    li .fine {
      margin: 0;
    }
  `,
})
export class SkillDialog {
  protected readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.aiPlan.connect);

  /** When Claude Code last called this server, in words; `null` when it never did. */
  readonly lastUsed = input.required<string | null>();
  readonly closed = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private readonly document = inject(DOCUMENT);
  private readonly window = this.document.defaultView;
  private timer: ReturnType<typeof setTimeout> | undefined;

  protected readonly systems: readonly { readonly system: System; readonly name: string }[] = [
    { system: 'unix', name: 'macOS, Linux' },
    { system: 'windows', name: 'Windows' },
  ];
  protected readonly system = signal<System>(
    /Win/.test(this.window?.navigator.userAgent ?? '') ? 'windows' : 'unix',
  );
  protected readonly install = computed(() => INSTALL[this.system()]);
  protected readonly connect = connectCommand(this.window?.location.origin);
  protected readonly agents = '~/.claude/agents/jobs-*.md';
  protected readonly uses = computed(() => {
    const { evaluate, prepare, logos, status } = this.w().uses;
    return [
      { command: '/jobs evaluate', what: evaluate },
      { command: '/jobs prepare', what: prepare },
      { command: '/jobs logos', what: logos },
      { command: '/jobs status', what: status },
    ];
  });
  protected readonly copied = signal<'connect' | 'install' | null>(null);

  constructor() {
    modal(this.dialog);
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  protected copy(which: 'connect' | 'install', text: string): void {
    this.window?.navigator.clipboard?.writeText(text).then(
      () => {
        this.copied.set(which);
        clearTimeout(this.timer);
        this.timer = setTimeout(() => this.copied.set(null), COPIED_MS);
      },
      () => undefined,
    );
  }

  protected close(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}
