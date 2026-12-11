import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Rail } from './rail';
import { tipOf } from '../../shared/tip/tip-testing';

describe('Rail', () => {
  function render(current: string | null): HTMLElement {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Rail);
    fixture.componentRef.setInput('items', [
      { id: 'digest', label: 'Digest', link: '/digest', icon: 'digest' },
      { id: 'settings', label: 'Settings', link: '/settings', icon: 'settings', bottom: true },
      { id: 'companies', label: 'Companies', link: '/companies', icon: 'companies' },
    ]);
    fixture.componentRef.setInput('current', current);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('links the items, the bottom ones after the spacer', () => {
    const element = render(null);
    const links = [...element.querySelectorAll('a:not(.logo)')];

    expect(links.map((a) => [a.textContent?.trim(), a.getAttribute('href')])).toEqual([
      ['Digest', '/digest'],
      ['Companies', '/companies'],
      ['Settings', '/settings'],
    ]);
    expect(element.querySelector('.spacer')?.nextElementSibling?.getAttribute('href')).toBe(
      '/settings',
    );
    expect(element.querySelector('[aria-current]')).toBeNull();
  });

  it('shows the spider mark as the home link', () => {
    const element = render(null);
    const logo = element.querySelector('a.logo');

    expect(logo?.getAttribute('href')).toBe('/');
    expect(logo?.getAttribute('aria-label')).toBe('Jobs crawler, home');
    expect(logo?.textContent?.trim()).toBe('');
    expect(logo?.querySelector('svg.mark[aria-hidden=true]')).not.toBeNull();
    expect(logo?.querySelectorAll('svg.mark ellipse, svg.mark circle')).toHaveLength(2);
  });

  it('marks the current item', () => {
    const element = render('settings');

    expect(element.querySelector('[aria-current=page]')?.textContent?.trim()).toBe('Settings');
  });

  it('shows how much waits on an icon as a badge and says it in the bubble', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Rail);
    fixture.componentRef.setInput('items', [
      { id: 'digest', label: 'Digest', link: '/digest', icon: 'digest', count: 0 },
      {
        id: 'settings',
        label: 'Settings',
        link: '/settings',
        icon: 'settings',
        count: 4,
        countWords: '4 wait for you: 4 places',
      },
    ]);
    fixture.detectChanges();
    const [digest, settings] = [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll('a:not(.logo)'),
    ];

    expect(digest.querySelector('.rail-n')).toBeNull();
    expect(tipOf(digest)).toBe('Digest');
    expect(settings.querySelector('.rail-n[aria-hidden=true]')?.textContent).toBe('4');
    expect(tipOf(settings)).toBe('Settings: 4 wait for you: 4 places');
    expect(settings.querySelector('.sr-only')?.textContent).toBe(
      'Settings, 4 wait for you: 4 places',
    );
  });
});
