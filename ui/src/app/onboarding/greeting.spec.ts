import { TestBed } from '@angular/core/testing';
import { Language } from '../i18n/language';
import { GREETING_STEP_MS, GreetingWord } from './greeting';

describe('GreetingWord', () => {
  afterEach(() => vi.restoreAllMocks());

  function render(language: Language, still: boolean, sinceLoad: number) {
    vi.spyOn(performance, 'now').mockReturnValue(sinceLoad);
    const fixture = TestBed.createComponent(GreetingWord);
    fixture.componentRef.setInput('language', language);
    fixture.componentRef.setInput('still', still);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return [...element.querySelectorAll('span')].map((span) => ({
      word: span.textContent?.trim(),
      lang: span.getAttribute('lang'),
      motion: span.className,
    }));
  }

  it('starts on the first word of the turn, still', () => {
    expect(render('en', false, 0)).toEqual([{ word: 'Grüezi', lang: 'de-CH', motion: '' }]);
  });

  it('lets the word before go up and out while the next comes in', () => {
    expect(render('ru', false, 2 * GREETING_STEP_MS)).toEqual([
      { word: 'Grüezi', lang: 'de-CH', motion: 'out' },
      { word: 'Bonjour', lang: 'fr', motion: 'in' },
    ]);
  });

  it('comes to rest on the greeting of the language after four words', () => {
    expect(render('ru', false, 4 * GREETING_STEP_MS)).toEqual([
      { word: 'Ciao', lang: 'it', motion: 'out' },
      { word: 'Привет', lang: 'ru', motion: 'in' },
    ]);
  });

  it('is plain text with no motion once the turn is over, before the 5 s of WCAG 2.2.2', () => {
    expect(render('de', false, 5 * GREETING_STEP_MS)).toEqual([
      { word: 'Hallo', lang: 'de', motion: '' },
    ]);
  });

  it('shows the greeting of the language at once when it stands still', () => {
    expect(render('en', true, 0)).toEqual([{ word: 'Hello', lang: 'en', motion: '' }]);
  });
});
