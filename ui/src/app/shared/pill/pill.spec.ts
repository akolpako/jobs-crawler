import { TestBed } from '@angular/core/testing';
import { Pill, PillTone } from './pill';

describe('Pill', () => {
  it.each(['neutral', 'violet', 'warn', 'ok', 'red'] as const)(
    'shows the %s tone',
    (tone: PillTone) => {
      const fixture = TestBed.createComponent(Pill);
      fixture.componentRef.setInput('text', 'Waiting for text');
      fixture.componentRef.setInput('tone', tone);
      fixture.detectChanges();

      const pill: HTMLElement = fixture.nativeElement.querySelector('.pill');
      expect(pill.textContent).toBe('Waiting for text');
      expect(pill.classList).toContain(tone);
      expect(pill.hasAttribute('title')).toBe(false);
    },
  );

  it('explains itself in a bubble', () => {
    const fixture = TestBed.createComponent(Pill);
    fixture.componentRef.setInput('text', 'Skipped');
    fixture.componentRef.setInput('hint', 'Sent no request');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.pill').getAttribute('aria-description')).toBe(
      'Sent no request',
    );
  });
});
