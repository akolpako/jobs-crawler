import { Component, computed, DestroyRef, inject, input, signal } from '@angular/core';

/** A line of the console: a command typed after the prompt, a tool the agent calls, or what it reports at the end. */
export interface ConsoleLine {
  readonly kind: 'prompt' | 'tool' | 'fin';
  readonly text: string;
}

/** The wait before the first key, the time per typed character, per output line, and before the next command. */
export const CONSOLE_START_MS = 300;
export const CONSOLE_KEY_MS = 40;
export const CONSOLE_LINE_MS = 350;
export const CONSOLE_PAUSE_MS = 600;

/** When the line starts to show, and when it is whole. */
function timeline(lines: readonly ConsoleLine[]): { from: number; to: number }[] {
  let at = CONSOLE_START_MS;
  return lines.map((line, i) => {
    if (line.kind === 'prompt' && i > 0) at += CONSOLE_PAUSE_MS;
    const from = at;
    at += line.kind === 'prompt' ? line.text.length * CONSOLE_KEY_MS : CONSOLE_LINE_MS;
    return { from, to: at };
  });
}

/** How long the whole play takes: the last line is whole by then. */
export function consoleLength(lines: readonly ConsoleLine[]): number {
  return timeline(lines).at(-1)?.to ?? 0;
}

/**
 * What each line shows `ms` after the console appeared: `null` while it has not started (it keeps its place), part of
 * a command while it is typed, the whole line once it is there.
 */
export function consoleFrame(lines: readonly ConsoleLine[], ms: number): (string | null)[] {
  const times = timeline(lines);
  return lines.map((line, i) => {
    const { from, to } = times[i];
    if (ms < from) return null;
    if (line.kind !== 'prompt' || ms >= to) return line.text;
    return line.text.slice(0, Math.floor((ms - from) / CONSOLE_KEY_MS));
  });
}

/**
 * The Claude Code console of page 8. It types `/jobs evaluate` and `/jobs prepare` and shows what they print, once,
 * and stands still on all lines in under the 5 s after which WCAG 2.2.2 asks for a way to pause it. Every line keeps its
 * place from the first frame, so nothing around the console moves. Revealed by timers, not CSS animations. A screen
 * reader skips it.
 */
@Component({
  selector: 'app-agent-console',
  host: { 'aria-hidden': 'true' },
  template: `
    @for (line of lines(); track $index) {
      @let shown = frame()[$index];
      <p
        [class.tool]="line.kind === 'tool'"
        [class.fin]="line.kind === 'fin'"
        [class.wait]="shown === null"
      >
        {{ line.kind === 'prompt' ? '› ' : '' }}{{ shown ?? line.text }}
      </p>
    }
  `,
  styles: `
    :host {
      --con-bg: oklch(19% 0.008 250);
      display: block;
      padding: 12px 16px;
      border-radius: var(--r-l);
      background: var(--con-bg);
      color: oklch(92% 0.005 250);
      font: 400 var(--t-meta) / 1.7 var(--font-num);
      font-family: 'Atkinson Hyperlegible Mono', Menlo, Consolas, ui-monospace, monospace;
      box-shadow: inset 0 0 0 1px oklch(30% 0.01 250);
    }
    p {
      margin: 0;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .wait {
      visibility: hidden;
    }
    .tool {
      color: oklch(78% 0.1 288);
    }
    .fin {
      color: oklch(80% 0.15 150);
    }
  `,
})
export class AgentConsole {
  readonly lines = input.required<readonly ConsoleLine[]>();
  /** The console shows all its lines from the first frame: no motion. */
  readonly still = input(false);

  private readonly start = performance.now();
  private readonly elapsed = signal(0);

  protected readonly frame = computed(() =>
    consoleFrame(this.lines(), this.still() ? Infinity : this.elapsed()),
  );

  constructor() {
    const timer = setInterval(() => {
      const ms = performance.now() - this.start;
      this.elapsed.set(ms);
      if (this.still() || ms >= consoleLength(this.lines())) clearInterval(timer);
    }, 20);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }
}
