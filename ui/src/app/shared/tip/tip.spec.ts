import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Tip } from './tip';

@Component({
  imports: [Tip],
  template: `
    <span id="plain" [appTip]="text()" tipReach>Score</span>
    <span id="cut" [appTip]="text()" tipCut="">A long role</span>
  `,
})
class Host {
  readonly text = signal<string | null>('Base 40 · Stack +16 = 56');
}

describe('Tip', () => {
  function render() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const plain: HTMLElement = fixture.nativeElement.querySelector('#plain');
    const cut: HTMLElement = fixture.nativeElement.querySelector('#cut');
    return { fixture, plain, cut };
  }

  function bubble(): HTMLElement | null {
    return document.querySelector<HTMLElement>('.tip-bubble');
  }

  function shown(): string | null {
    const open = bubble();
    return open && !open.hidden ? open.textContent : null;
  }

  afterEach(() => bubble()?.remove());

  it('tells readers its text as the description and puts a plain element into the Tab order', () => {
    const { plain } = render();

    expect(plain.getAttribute('aria-description')).toBe('Base 40 · Stack +16 = 56');
    expect(plain.getAttribute('tabindex')).toBe('0');
    expect(plain.title).toBe('');
  });

  it.each([
    ['hover', 'mouseenter'],
    ['focus', 'focusin'],
    ['tap', 'click'],
  ])('opens on %s and hides from readers', (_, event) => {
    const { plain } = render();

    plain.dispatchEvent(new Event(event, { bubbles: true }));

    expect(shown()).toBe('Base 40 · Stack +16 = 56');
    expect(bubble()?.getAttribute('role')).toBe('tooltip');
    expect(bubble()?.getAttribute('aria-hidden')).toBe('true');
  });

  it('closes on Esc', () => {
    const { plain } = render();
    plain.dispatchEvent(new Event('mouseenter'));

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));

    expect(shown()).toBeNull();
  });

  it('closes on a scroll', () => {
    const { plain } = render();
    plain.dispatchEvent(new Event('mouseenter'));

    document.dispatchEvent(new Event('scroll'));

    expect(shown()).toBeNull();
  });

  it('stays open on a scroll while the keyboard is on its element in view', () => {
    const { plain } = render();
    vi.spyOn(plain, 'matches').mockReturnValue(true);
    vi.spyOn(plain, 'getBoundingClientRect').mockReturnValue(new DOMRect(10, 100, 40, 22));
    plain.focus();

    document.dispatchEvent(new Event('scroll'));

    expect(shown()).toBe('Base 40 · Stack +16 = 56');
  });

  it('closes on a scroll that takes its element out of view', () => {
    const { plain } = render();
    vi.spyOn(plain, 'matches').mockReturnValue(true);
    vi.spyOn(plain, 'getBoundingClientRect').mockReturnValue(new DOMRect(10, -80, 40, 22));
    plain.focus();

    document.dispatchEvent(new Event('scroll'));

    expect(shown()).toBeNull();
  });

  it('stays open after the mouse leaves an element that has the focus', () => {
    const { plain } = render();
    plain.focus();
    plain.dispatchEvent(new Event('mouseenter'));

    plain.dispatchEvent(new Event('mouseleave'));

    expect(shown()).toBe('Base 40 · Stack +16 = 56');
  });

  it('closes when the mouse leaves an element without the focus', () => {
    const { plain } = render();
    plain.dispatchEvent(new Event('mouseenter'));

    plain.dispatchEvent(new Event('mouseleave'));

    expect(shown()).toBeNull();
  });

  it('keeps 8px inside a 390px window', () => {
    vi.stubGlobal('innerWidth', 390);
    vi.stubGlobal('innerHeight', 800);
    const { plain } = render();
    vi.spyOn(plain, 'getBoundingClientRect').mockReturnValue({
      left: 300,
      top: 200,
      bottom: 220,
    } as DOMRect);
    vi.spyOn(HTMLElement.prototype, 'offsetWidth', 'get').mockReturnValue(200);
    vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(30);

    plain.dispatchEvent(new Event('mouseenter'));

    expect(bubble()?.style.left).toBe('182px');
    expect(bubble()?.style.top).toBe('164px');
    vi.unstubAllGlobals();
  });

  it('opens under an element at the top of the window', () => {
    vi.stubGlobal('innerHeight', 800);
    const { plain } = render();
    vi.spyOn(plain, 'getBoundingClientRect').mockReturnValue({
      left: 20,
      top: 10,
      bottom: 30,
    } as DOMRect);
    vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(30);

    plain.dispatchEvent(new Event('mouseenter'));

    expect(bubble()?.style.top).toBe('36px');
    vi.unstubAllGlobals();
  });

  it('shows a cut text in full only while it is cut, and adds no description of its own text', () => {
    const { cut } = render();
    vi.spyOn(cut, 'scrollWidth', 'get').mockReturnValue(100);
    vi.spyOn(cut, 'clientWidth', 'get').mockReturnValue(100);

    cut.dispatchEvent(new Event('mouseenter'));

    expect(shown()).toBeNull();
    expect(cut.getAttribute('aria-description')).toBeNull();
    expect(cut.getAttribute('tabindex')).toBeNull();
  });

  it('shows a text that is cut', () => {
    const { cut } = render();
    vi.spyOn(cut, 'scrollWidth', 'get').mockReturnValue(180);
    vi.spyOn(cut, 'clientWidth', 'get').mockReturnValue(100);

    cut.dispatchEvent(new Event('mouseenter'));

    expect(shown()).toBe('Base 40 · Stack +16 = 56');
  });

  it.each([
    ['shows the new text', 'Stopping…', 'Stopping…'],
    ['closes when there is no text left', null, null],
  ])('%s while it is open', async (_, text, expected) => {
    const { fixture, plain } = render();
    plain.dispatchEvent(new Event('mouseenter'));

    fixture.componentInstance.text.set(text);
    await fixture.whenStable();

    expect(shown()).toBe(expected);
  });

  it('has no bubble and no description without a text', () => {
    const { fixture, plain } = render();
    fixture.componentInstance.text.set(null);
    fixture.detectChanges();

    plain.dispatchEvent(new Event('mouseenter'));

    expect(shown()).toBeNull();
    expect(plain.getAttribute('aria-description')).toBeNull();
  });
});
