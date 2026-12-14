import { afterNextRender, Component, ElementRef, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { StatusIcon } from '../status-icon/status-icon';

/**
 * A save refused because what is stored changed meanwhile: what was refused and the one way on, which keeps what the
 * user typed. It takes the focus when it shows, so it is in view wherever the save was pressed.
 */
@Component({
  selector: 'app-save-conflict',
  imports: [StatusIcon],
  template: `
    <app-status-icon kind="warn" />
    <span class="text" role="alert">{{ text() }}</span>
    <button type="button" class="btn" data-edit-handoff (click)="reloaded.emit()">
      {{ t().shared.saveConflict.reload }}
    </button>
  `,
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 10px;
      padding: 8px 0;
      font-size: var(--t-body);
    }
    .text {
      flex: 1 1 200px;
      min-width: 0;
    }
  `,
  host: { tabindex: '-1' },
})
export class SaveConflict {
  protected readonly t = inject(I18n).t;
  /** What was refused: the server's detail, in the main language, or the words of the page. */
  readonly text = input.required<string>();
  readonly reloaded = output();

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    afterNextRender(() => host.focus());
  }
}
