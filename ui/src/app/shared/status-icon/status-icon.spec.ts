import { TestBed } from '@angular/core/testing';
import { IconKind, StatusIcon } from './status-icon';

describe('StatusIcon', () => {
  function render(kind: IconKind, label?: string): HTMLElement {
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
    ['info', 'For your information'],
  ] as const)('draws %s with its own glyph and says %s', (kind, word) => {
    const icon = render(kind);

    expect(icon.classList).toContain(kind);
    expect(icon.hasAttribute('title')).toBe(false);
    expect(icon.hasAttribute('aria-description')).toBe(false);
    expect(icon.textContent?.trim()).toBe(word);
    expect(icon.querySelector('path')?.getAttribute('d')).toBeTruthy();
  });

  it('gives each state a different glyph', () => {
    const glyphs = (['ok', 'fail', 'warn', 'run', 'idle', 'info'] as const).map((kind) =>
      render(kind).querySelector('path')?.getAttribute('d'),
    );

    expect(new Set(glyphs).size).toBe(6);
  });

  it.each(['ok', 'fail', 'warn', 'run', 'idle', 'info'] as const)(
    'gives %s a hand that turns only while running',
    (kind) => {
      expect(render(kind).querySelectorAll('.hand')).toHaveLength(kind === 'run' ? 1 : 0);
    },
  );

  it('takes a word of its own', () => {
    expect(render('idle', 'Skipped').textContent?.trim()).toBe('Skipped');
  });
});
