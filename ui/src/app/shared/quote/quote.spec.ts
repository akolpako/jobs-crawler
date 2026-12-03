import { TestBed } from '@angular/core/testing';
import { Quote } from './quote';

describe('Quote', () => {
  it('shows the quote and who cites it', () => {
    const fixture = TestBed.createComponent(Quote);
    fixture.componentRef.setInput('text', 'Fliessend Deutsch (C1)');
    fixture.componentRef.setInput('cite', 'Language');
    fixture.detectChanges();
    const quote: HTMLElement = fixture.nativeElement.querySelector('blockquote');

    expect(quote.firstChild?.textContent?.trim()).toBe('Fliessend Deutsch (C1)');
    expect(quote.querySelector('cite')?.textContent).toBe('Language');
  });

  it('shows the quote alone', () => {
    const fixture = TestBed.createComponent(Quote);
    fixture.componentRef.setInput('text', 'Senior');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('cite')).toBeNull();
  });
});
