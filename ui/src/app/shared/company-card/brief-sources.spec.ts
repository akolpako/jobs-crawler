import { TestBed } from '@angular/core/testing';
import { BriefSource, BriefSources } from './brief-sources';

describe('BriefSources', () => {
  afterEach(() => localStorage.clear());

  function render(sources: readonly BriefSource[]): HTMLElement {
    const fixture = TestBed.createComponent(BriefSources);
    fixture.componentRef.setInput('sources', sources);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  const links = (element: ParentNode) => [...element.querySelectorAll('a')];
  const names = (element: ParentNode) => links(element).map((link) => link.textContent?.trim());
  const pages = (count: number): BriefSource[] =>
    Array.from({ length: count }, (_, n) => ({
      title: `Page ${n + 1}`,
      url: `https://example.com/${n + 1}`,
    }));

  it('draws nothing without sources', () => {
    expect(render([]).textContent?.trim()).toBe('');
  });

  it('names a page by its title and without one by its site, and opens it apart', () => {
    const element = render([
      { title: 'Annual report <b>2026</b>', url: 'https://example.com/report' },
      { title: null, url: 'https://www.news.example.org/a?b=1' },
      { title: '  ', url: 'https://example.net/' },
    ]);

    expect(element.querySelector('ul')?.getAttribute('aria-label')).toBe('Sources');
    expect(names(element)).toEqual([
      'Annual report <b>2026</b>',
      'news.example.org',
      'example.net',
    ]);
    expect(links(element)[1].getAttribute('href')).toBe('https://www.news.example.org/a?b=1');
    expect(links(element)[0].getAttribute('target')).toBe('_blank');
    expect(links(element)[0].getAttribute('rel')).toBe('noopener noreferrer');
  });

  it('shows four links at once', () => {
    const element = render(pages(4));

    expect(links(element)).toHaveLength(4);
    expect(element.querySelector('app-more')).toBeNull();
  });

  it('keeps all but three of a longer list closed, and counts them', () => {
    const element = render(pages(20));

    expect(links(element)).toHaveLength(20);
    expect(links(element.querySelector('app-more')!)).toHaveLength(17);
    expect(element.querySelector('summary')?.textContent?.trim()).toBe('17 more sources');
  });
});
