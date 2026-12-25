import { TestBed } from '@angular/core/testing';
import { ProviderLogo } from './provider-logo';

describe('ProviderLogo', () => {
  it('draws the mark of the provider, hidden from a screen reader as the name stands beside it', () => {
    const fixture = TestBed.createComponent(ProviderLogo);
    fixture.componentRef.setInput('provider', 'anthropic');
    fixture.detectChanges();
    const svg: SVGElement = fixture.nativeElement.querySelector('svg');

    expect(svg.getAttribute('aria-hidden')).toBe('true');
    expect(svg.querySelector('path')!.getAttribute('d')).toBeTruthy();
  });
});
