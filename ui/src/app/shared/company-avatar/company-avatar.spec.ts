import { TestBed } from '@angular/core/testing';
import { CompanyAvatar, initials, LEGAL_SUFFIXES } from './company-avatar';

describe('initials', () => {
  it('takes the first letters of two words without the legal suffix', () => {
    expect(initials('Halden Pay AG', LEGAL_SUFFIXES)).toBe('HP');
    expect(initials('Ferrovia SA', LEGAL_SUFFIXES)).toBe('F');
  });

  it('gives a question mark for a hidden employer', () => {
    expect(initials(null, LEGAL_SUFFIXES)).toBe('?');
    expect(initials('AG', LEGAL_SUFFIXES)).toBe('?');
  });
});

describe('CompanyAvatar', () => {
  it('shows the initials in grey, the same for every company', () => {
    const fixture = TestBed.createComponent(CompanyAvatar);
    fixture.componentRef.setInput('name', 'Rotsee Mobility AG');
    fixture.componentRef.setInput('size', 48);
    fixture.detectChanges();

    const avatar: HTMLElement = fixture.nativeElement.querySelector('.avatar');
    expect(avatar.textContent).toBe('RM');
    expect(avatar.style.width).toBe('48px');
    expect(avatar.classList).toContain('large');
    expect(avatar.getAttribute('style')).not.toContain('background');
    expect(avatar.getAttribute('style')).not.toContain('color');
  });

  it('uses the suffixes of the settings', () => {
    const fixture = TestBed.createComponent(CompanyAvatar);
    fixture.componentRef.setInput('name', 'Nordhang Software Sàrl');
    fixture.componentRef.setInput('suffixes', ['Sàrl', 'Software']);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toBe('N');
  });

  it('shows the logo on its plate instead of the initials', () => {
    const fixture = TestBed.createComponent(CompanyAvatar);
    fixture.componentRef.setInput('name', 'Rotsee Mobility AG');
    fixture.componentRef.setInput('logo', '/api/companies/c1/logo');
    fixture.componentRef.setInput('size', 28);
    fixture.detectChanges();

    const avatar: HTMLElement = fixture.nativeElement.querySelector('.avatar');
    expect(avatar.classList).toContain('logo');
    expect(avatar.style.width).toBe('28px');
    expect(avatar.textContent?.trim()).toBe('');
    expect(avatar.querySelector('img')?.getAttribute('src')).toBe('/api/companies/c1/logo');
    expect(avatar.querySelector('img')?.getAttribute('alt')).toBe('');
    expect(getComputedStyle(avatar).backgroundColor).toBe('rgb(255, 255, 255)');
  });

  it('shows the initials when the logo does not load', () => {
    const fixture = TestBed.createComponent(CompanyAvatar);
    fixture.componentRef.setInput('name', 'Rotsee Mobility AG');
    fixture.componentRef.setInput('logo', '/api/companies/c1/logo');
    fixture.detectChanges();

    fixture.nativeElement.querySelector('img').dispatchEvent(new Event('error'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.querySelector('.avatar').textContent).toBe('RM');
  });

  it('tries another logo after one did not load', () => {
    const fixture = TestBed.createComponent(CompanyAvatar);
    fixture.componentRef.setInput('name', 'Rotsee Mobility AG');
    fixture.componentRef.setInput('logo', '/api/companies/c1/logo');
    fixture.detectChanges();
    fixture.nativeElement.querySelector('img').dispatchEvent(new Event('error'));
    fixture.detectChanges();

    fixture.componentRef.setInput('logo', '/api/companies/c2/logo');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('img')?.getAttribute('src')).toBe(
      '/api/companies/c2/logo',
    );
  });
});
