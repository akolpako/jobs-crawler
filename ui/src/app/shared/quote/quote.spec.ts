import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Quote } from './quote';

@Component({
  imports: [Quote],
  template: `<app-quote text="Senior" /><app-quote text="Fliessend Deutsch (C1)" />`,
})
class TwoQuotes {}

describe('Quote', () => {
  it('stands apart from the quote above it', () => {
    const fixture = TestBed.createComponent(TwoQuotes);
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();

    const margins = [...fixture.nativeElement.querySelectorAll('app-quote')].map(
      (quote) => getComputedStyle(quote as Element).marginTop,
    );

    expect(margins).toEqual(['0px', '8px']);
    fixture.nativeElement.remove();
  });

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
