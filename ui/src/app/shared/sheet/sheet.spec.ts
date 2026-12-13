import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Sheet } from './sheet';

@Component({
  imports: [Sheet],
  template: `
    <app-sheet
      [variant]="variant()"
      [stackPane]="stack()"
      [noPane]="noPane()"
      paneLabel="Selected run"
    >
      <p>one column</p>
      <ol list>
        runs
      </ol>
      <div pane>run</div>
      <p keys>j k</p>
    </app-sheet>
  `,
})
class Host {
  readonly variant = signal<'split' | 'one' | 'wide'>('split');
  readonly stack = signal(false);
  readonly noPane = signal(false);
}

describe('Sheet', () => {
  function render(variant: 'split' | 'one' | 'wide'): HTMLElement {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.variant.set(variant);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('.sheet');
  }

  it.each(['split', 'wide'] as const)(
    'puts the list and the pane side by side in %s',
    (variant) => {
      const sheet = render(variant);

      expect(sheet.classList).toContain(variant);
      expect(sheet.querySelector('.listcol ol')?.textContent?.trim()).toBe('runs');
      expect(sheet.querySelector('.pane')?.getAttribute('aria-label')).toBe('Selected run');
      expect(sheet.querySelector('.pane div')?.textContent).toBe('run');
      expect(sheet.querySelector('.keys p')?.textContent).toBe('j k');
    },
  );

  it('can put the pane under the list on narrow screens', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.stack.set(true);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.pane').classList).toContain('stack');
  });

  it('lets the list take the width when there is nothing beside it', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.noPane.set(true);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.sheet').classList).toContain('no-pane');
  });

  it('shows one column', () => {
    const sheet = render('one');

    expect(sheet.classList).toContain('one');
    expect(sheet.querySelector('p')?.textContent).toBe('one column');
    expect(sheet.querySelector('.pane')).toBeNull();
  });
});
