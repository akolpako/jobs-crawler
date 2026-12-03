import { TestBed } from '@angular/core/testing';
import { KeyHints } from './key-hints';

describe('KeyHints', () => {
  it('shows each key with what it does', () => {
    const fixture = TestBed.createComponent(KeyHints);
    fixture.componentRef.setInput('hints', [
      { keys: ['j', 'k'], label: 'move' },
      { keys: ['s'], label: 'shortlist' },
    ]);
    fixture.detectChanges();
    const spans = [...fixture.nativeElement.querySelectorAll('span')] as HTMLElement[];

    expect(spans.map((span) => span.textContent?.trim())).toEqual(['jk move', 's shortlist']);
    expect(spans[0].querySelectorAll('kbd')).toHaveLength(2);
  });
});
