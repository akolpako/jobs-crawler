import { ComponentFixture, TestBed } from '@angular/core/testing';
import { textOf } from './plan-testing';
import { SkillDialog } from './skill-dialog';

describe('SkillDialog', () => {
  let fixture: ComponentFixture<SkillDialog>;
  let element: HTMLElement;

  function open(lastUsed: string | null = null): void {
    fixture = TestBed.createComponent(SkillDialog);
    fixture.componentRef.setInput('lastUsed', lastUsed);
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll('button')].find((each) => textOf(each) === label)!;
  }

  afterEach(() => vi.unstubAllGlobals());

  it('connects Claude Code to the address of the page', () => {
    open();

    expect(textOf(element.querySelector('pre'))).toBe(
      `claude mcp add --transport http --scope user jobs ${location.origin}/mcp`,
    );
  });

  it('gives the commands of the system chosen', () => {
    open();
    const install = element.querySelectorAll('pre')[1];

    expect(textOf(install)).toContain('ln -sfn "$PWD/claude/skills/jobs"');
    button('Windows').click();
    fixture.detectChanges();

    expect(textOf(install)).toContain('Copy-Item -Recurse claude\\skills\\jobs');
    expect(button('Windows').getAttribute('aria-pressed')).toBe('true');
  });

  it.each([
    [null, 'Set up the /jobs skill', 'Not connected yet'],
    ['today, 14:02', '/jobs skill', 'Connected: last used today, 14:02.'],
  ])('says whether the skill has called this server: %s', (lastUsed, title, state) => {
    open(lastUsed);

    expect(textOf(element.querySelector('h2'))).toBe(title);
    expect(textOf(element)).toContain(state);
  });

  it('copies a command and says so for a moment', async () => {
    vi.useFakeTimers();
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, userAgent: '', clipboard: { writeText } });
    open();

    button('Copy').click();
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();

    expect(writeText).toHaveBeenCalledWith(expect.stringContaining('claude mcp add'));
    expect(button('Copied')).toBeDefined();
    await vi.advanceTimersByTimeAsync(1200);
    fixture.detectChanges();
    expect(button('Copied')).toBeUndefined();
    vi.useRealTimers();
  });

  it('closes on its button and on Esc', () => {
    open();
    let closed = 0;
    fixture.componentInstance.closed.subscribe(() => closed++);

    button('Close').click();
    element
      .querySelector('dialog')!
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));

    expect(closed).toBe(2);
  });
});
