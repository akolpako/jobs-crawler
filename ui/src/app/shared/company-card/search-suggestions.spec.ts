import { TestBed } from '@angular/core/testing';
import { SearchSuggestions } from './search-suggestions';

const HTML =
  '<style>.chip{color:red}</style><a class="chip" href="https://example.com/s">payments</a>';

describe('SearchSuggestions', () => {
  async function render(suggestions: readonly string[]): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(SearchSuggestions);
    fixture.componentRef.setInput('suggestions', suggestions);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the HTML unchanged in a frame that runs no script and has its own origin', async () => {
    const element = await render([HTML]);
    const frame = element.querySelector('iframe')!;

    expect(frame.getAttribute('sandbox')).toBe('allow-popups allow-popups-to-escape-sandbox');
    expect(frame.getAttribute('srcdoc')).toContain(HTML);
    expect(frame.getAttribute('srcdoc')).toContain('<base target="_blank">');
    expect(frame.title).toBe('Search suggestions');
    expect(element.querySelector('a')).toBeNull();
  });

  it('gives every search a frame with a title of its own', async () => {
    const element = await render([HTML, '<p>second</p>']);

    expect([...element.querySelectorAll('iframe')].map((frame) => frame.title)).toEqual([
      'Search suggestions 1',
      'Search suggestions 2',
    ]);
  });

  it('shows nothing without suggestions', async () => {
    const element = await render([]);

    expect(element.querySelector('iframe')).toBeNull();
  });
});
