import { TestBed } from '@angular/core/testing';
import { COPIED_MS, Files } from './files';

describe('Files', () => {
  afterEach(() => vi.useRealTimers());

  it('copies a path on click and says so for a while', async () => {
    vi.useFakeTimers();
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    const fixture = TestBed.createComponent(Files);
    fixture.componentRef.setInput('files', [
      { kind: 'CV', path: '/Users/me/applys/Halden/cv.pdf' },
      { kind: 'Letter', path: '/Users/me/applys/Halden/letter.pdf' },
    ]);
    const copied: string[] = [];
    fixture.componentInstance.pathCopied.subscribe((path) => copied.push(path));
    fixture.detectChanges();
    const button: HTMLButtonElement = fixture.nativeElement.querySelectorAll('button')[1];

    button.click();
    fixture.detectChanges();

    expect(writeText).toHaveBeenCalledWith('/Users/me/applys/Halden/letter.pdf');
    expect(copied).toEqual(['/Users/me/applys/Halden/letter.pdf']);
    expect(button.classList).toContain('copied');
    expect(fixture.nativeElement.querySelector('[aria-live]').textContent).toBe('Copied');

    vi.advanceTimersByTime(COPIED_MS);
    fixture.detectChanges();
    expect(button.classList).not.toContain('copied');
  });

  it('shows the kind of each file', () => {
    const fixture = TestBed.createComponent(Files);
    fixture.componentRef.setInput('files', [{ kind: 'Note', path: '/a/b.md' }]);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.kind').textContent).toBe('Note');
  });
});
