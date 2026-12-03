import { TestBed } from '@angular/core/testing';
import { StatusIcon, StatusKind } from './status-icon';

describe('StatusIcon', () => {
  function render(kind: StatusKind, label?: string): HTMLElement {
    const fixture = TestBed.createComponent(StatusIcon);
    fixture.componentRef.setInput('kind', kind);
    if (label) fixture.componentRef.setInput('label', label);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('.st');
  }

  it.each([
    ['ok', 'Succeeded'],
    ['fail', 'Failed'],
    ['warn', 'Finished with a problem'],
    ['run', 'Running'],
    ['idle', 'Did not run'],
  ] as const)('draws %s with its own glyph and says %s', (kind, word) => {
    const icon = render(kind);

    expect(icon.classList).toContain(kind);
    expect(icon.title).toBe(word);
    expect(icon.textContent?.trim()).toBe(word);
    expect(icon.querySelector('path')?.getAttribute('d')).toBeTruthy();
  });

  it('gives each state a different glyph', () => {
    const glyphs = (['ok', 'fail', 'warn', 'run', 'idle'] as const).map((kind) =>
      render(kind).querySelector('path')?.getAttribute('d'),
    );

    expect(new Set(glyphs).size).toBe(5);
  });

  it('takes a word of its own', () => {
    expect(render('idle', 'Skipped').title).toBe('Skipped');
  });
});
