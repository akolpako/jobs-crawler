import { TestBed } from '@angular/core/testing';
import { Who } from './who';

describe('Who', () => {
  function render(inputs: Record<string, unknown>): HTMLElement {
    const fixture = TestBed.createComponent(Who);
    for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('links the role to the posting', () => {
    const element = render({
      role: 'Java Engineer',
      company: 'Sihltal Logistics AG',
      city: 'Zurich',
      href: 'https://example.org/1',
    });

    expect(element.querySelector('a.role')?.getAttribute('href')).toBe('https://example.org/1');
    expect(element.querySelector('a.role')?.getAttribute('title')).toBe('Java Engineer');
    expect(element.querySelector('.where')?.textContent).toBe('Sihltal Logistics AG, Zurich');
    expect(element.querySelector('.avatar')?.textContent).toBe('SL');
  });

  it('names a hidden employer and shows the role as text without a link', () => {
    const element = render({ role: 'Java Engineer', company: null });

    expect(element.querySelector('a')).toBeNull();
    expect(element.querySelector('.where')?.textContent).toBe('Hidden employer');
    expect(element.querySelector('.avatar')?.textContent).toBe('?');
  });

  it('shows the logo of the company when it has one', () => {
    const element = render({
      role: 'Java Engineer',
      company: 'Sihltal Logistics AG',
      logo: '/api/companies/c1/logo',
    });

    expect(element.querySelector('.avatar img')?.getAttribute('src')).toBe(
      '/api/companies/c1/logo',
    );
  });
});
