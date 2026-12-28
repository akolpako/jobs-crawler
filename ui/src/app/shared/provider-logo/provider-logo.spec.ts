import { TestBed } from '@angular/core/testing';
import { ProviderLogo } from './provider-logo';

describe('ProviderLogo', () => {
  it.each(['anthropic', 'openai', 'gemini'] as const)(
    'draws the mark of %s, hidden from a screen reader',
    (provider) => {
      const fixture = TestBed.createComponent(ProviderLogo);
      fixture.componentRef.setInput('provider', provider);
      fixture.detectChanges();
      const svg: SVGElement = fixture.nativeElement.querySelector('svg');

      expect(svg.getAttribute('aria-hidden')).toBe('true');
      expect(svg.querySelector('path')!.getAttribute('d')).toBeTruthy();
    },
  );
});
