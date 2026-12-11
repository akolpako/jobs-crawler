import { Component, computed, inject, input } from '@angular/core';
import { HelpState } from '../help/help-state';
import { SideCard } from '../side-card/side-card';

/**
 * The card at the bottom of a stage's side panel: who acts at this stage and how it starts. The text and links are
 * projected by the page. With `collapsible`, the id of the stage, it is one line folded to its title until the user
 * opens it; the choice is remembered for that stage.
 */
@Component({
  selector: 'app-stage-hint',
  imports: [SideCard],
  template: `
    <app-side-card [title]="title()" [note]="note()" [fold]="fold()" (toggled)="setOpen($event)">
      <div class="hint"><ng-content /></div>
    </app-side-card>
  `,
  styles: `
    .hint {
      display: grid;
      gap: 6px;
      color: var(--muted);
      line-height: 1.4;
    }
    .hint ::ng-deep a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    .hint ::ng-deep a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .hint ::ng-deep b {
      color: var(--text);
      font-weight: 500;
    }
  `,
})
export class StageHint {
  private readonly help = inject(HelpState);
  readonly title = input.required<string>();
  readonly note = input<string>();
  /** The id of the stage, such as `review`; none for a card that always shows its text. */
  readonly collapsible = input<string>();
  protected readonly fold = computed(() => {
    const id = this.collapsible();
    return id === undefined
      ? undefined
      : { id: `hint-${id}`, open: this.help.openHints().includes(id) };
  });

  protected setOpen(open: boolean): void {
    const id = this.collapsible();
    if (id !== undefined) this.help.setHintOpen(id, open);
  }
}
