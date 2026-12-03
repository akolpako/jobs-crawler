import { TestBed } from '@angular/core/testing';
import { located, vacancyPlace } from '../../api/place-testing';
import { PostingBox, PostingView } from './posting-box';

const POSTING: PostingView = {
  id: 'v1',
  site: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
  date: '11 Nov',
  label: 'earlier',
  role: 'Senior Software Engineer (Java)',
  company: 'Brunnmatt Systems AG',
  location: located('3011 Bern', vacancyPlace('bern', 'Bern', 'Bern')),
  status: 'New',
  tone: 'violet',
  href: '/vacancy/v1',
};

describe('PostingBox', () => {
  function render() {
    const fixture = TestBed.createComponent(PostingBox);
    fixture.componentRef.setInput('posting', POSTING);
    fixture.detectChanges();
    const opened: string[] = [];
    fixture.componentInstance.opened.subscribe((id) => opened.push(id));
    return { element: fixture.nativeElement as HTMLElement, opened };
  }

  it('shows site, date, role, company, place and status', () => {
    const { element } = render();

    expect(element.querySelector('.head')?.textContent?.trim()).toBe(
      'jobs.chjobs.ch, 11 Nov · earlier',
    );
    expect(element.querySelector('a.role')?.getAttribute('href')).toBe('/vacancy/v1');
    expect(element.querySelector('.where')?.textContent?.trim()).toBe(
      'Brunnmatt Systems AG · Bern',
    );
    expect(element.querySelector('app-pill')?.textContent?.trim()).toBe('New');
  });

  it('asks the page to open the vacancy on a plain click', () => {
    const { element, opened } = render();
    const click = new MouseEvent('click', { bubbles: true, cancelable: true, button: 0 });

    element.querySelector('a.role')!.dispatchEvent(click);

    expect(opened).toEqual(['v1']);
    expect(click.defaultPrevented).toBe(true);
  });

  it('leaves a click with a modifier to the browser', () => {
    const { element, opened } = render();

    element
      .querySelector('a.role')!
      .dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, metaKey: true }));

    expect(opened).toEqual([]);
  });
});
