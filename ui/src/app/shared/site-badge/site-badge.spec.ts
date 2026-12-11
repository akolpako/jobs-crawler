import { TestBed } from '@angular/core/testing';
import { SiteBadge } from './site-badge';

describe('SiteBadge', () => {
  function render(letter: string | null, color: string | null): HTMLElement {
    const fixture = TestBed.createComponent(SiteBadge);
    fixture.componentRef.setInput('name', 'jobs.ch');
    fixture.componentRef.setInput('letter', letter);
    fixture.componentRef.setInput('color', color);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('draws the letter of the site on its colour and names the site', () => {
    const element = render('J', '#e30613');
    const badge = element.querySelector<HTMLElement>('.badge')!;

    expect(badge.dataset['letter']).toBe('J');
    expect(badge.style.getPropertyValue('--site')).toBe('#e30613');
    expect(badge.hasAttribute('title')).toBe(false);
    expect(element.querySelector('.sr-only')?.textContent).toBe('jobs.ch');
  });

  it('shows a question mark for a site without an adapter', () => {
    expect(render(null, null).querySelector<HTMLElement>('.badge')?.dataset['letter']).toBe('?');
  });
});
