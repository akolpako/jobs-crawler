import { TestBed } from '@angular/core/testing';
import { markLine, markQuote, minusMarks, textBlocks, VacancyText } from './vacancy-text';
import { I18n } from '../../i18n/i18n';
import { TextLanguage } from './text-language';

describe('textBlocks', () => {
  it('makes paragraphs of lines and lists of the items that follow each other', () => {
    const blocks = textBlocks('About us\n- Java\n- Kafka\n\nWhat we offer', []);

    expect(blocks.map((block) => block.kind)).toEqual(['p', 'ul', 'p']);
    expect(blocks[1]).toEqual({
      kind: 'ul',
      items: [[{ text: 'Java', marked: false }], [{ text: 'Kafka', marked: false }]],
    });
  });
});

describe('markQuote', () => {
  it('marks the quote ignoring case, kinds of quotes and dashes and extra spaces', () => {
    const pieces = markQuote('Sie sprechen „fliessend“ Deutsch – zwingend.', [
      'SIE SPRECHEN "fliessend"  deutsch - zwingend',
    ]);

    expect(pieces).toEqual([
      { text: 'Sie sprechen „fliessend“ Deutsch – zwingend', marked: true },
      { text: '.', marked: false },
    ]);
  });

  it('marks the quote of every rule', () => {
    expect(markQuote('Senior level, German C1 required', ['german c1', 'senior'])).toEqual([
      { text: 'Senior', marked: true },
      { text: ' level, ', marked: false },
      { text: 'German C1', marked: true },
      { text: ' required', marked: false },
    ]);
  });

  it('keeps the earlier quote where two rules quote overlapping words', () => {
    expect(markQuote('German C1 required', ['german c1', 'c1 required'])).toEqual([
      { text: 'German C1', marked: true },
      { text: ' required', marked: false },
    ]);
  });

  it('leaves a line without the quote as it is', () => {
    expect(markQuote('Java and Kafka', ['German'])).toEqual([
      { text: 'Java and Kafka', marked: false },
    ]);
  });
});

describe('markLine', () => {
  const consulting = { n: 2, quote: 'we are a consulting firm', label: 'Consulting' };
  const onSite = { n: 3, quote: '3 days on site', label: 'Commute' };

  it('marks the filter quote and each minus quote where they stand', () => {
    const pieces = markLine(
      'We are a consulting firm, German C1, 3 days on site.',
      ['German C1'],
      [onSite, consulting],
    );

    expect(pieces).toEqual([
      { text: 'We are a consulting firm', marked: false, minus: consulting },
      { text: ', ', marked: false },
      { text: 'German C1', marked: true },
      { text: ', ', marked: false },
      { text: '3 days on site', marked: false, minus: onSite },
      { text: '.', marked: false },
    ]);
  });

  it('finds a quote over a run of spaces in the line', () => {
    expect(markLine('Work  3 days\u00A0on site', [], [onSite])).toEqual([
      { text: 'Work  ', marked: false },
      { text: '3 days\u00A0on site', marked: false, minus: onSite },
    ]);
  });

  it('keeps the filter quote and the lower minus where quotes overlap', () => {
    const pieces = markLine(
      'We are a consulting firm',
      ['consulting'],
      [consulting, { n: 1, quote: 'a consulting', label: 'Other' }],
    );

    expect(pieces.filter((piece) => piece.marked || piece.minus)).toEqual([
      { text: 'consulting', marked: true },
    ]);
  });
});

describe('minusMarks', () => {
  it('labels quotes with the texts of their minuses and leaves out unknown minuses', () => {
    expect(
      minusMarks(
        [
          { n: 2, quote: 'consulting firm' },
          { n: 9, quote: 'gone' },
        ],
        [{ n: 2, text: 'Consulting' }],
      ),
    ).toEqual([{ n: 2, quote: 'consulting firm', label: 'Consulting' }]);
  });
});

describe('VacancyText', () => {
  function render(text: string | null, quotes: string[] = []): HTMLElement {
    const fixture = TestBed.createComponent(VacancyText);
    fixture.componentRef.setInput('text', text);
    fixture.componentRef.setInput('quotes', quotes);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('shows the text with the quote marked', () => {
    const element = render('We offer:\n- German C1 is required', ['german c1']);

    expect(element.querySelector('p')?.textContent?.trim()).toBe('We offer:');
    expect(element.querySelector('li')?.textContent?.trim()).toBe('German C1 is required');
    expect(element.querySelector('li mark')?.textContent).toBe('German C1');
  });

  it('marks the quote of each rule in its own line', () => {
    const element = render('Senior engineer\n- German C1 is required', ['senior', 'german c1']);

    expect([...element.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual([
      'Senior',
      'German C1',
    ]);
  });

  it('marks the quotes of minuses, names the minus and reveals one by its number', () => {
    const fixture = TestBed.createComponent(VacancyText);
    fixture.componentRef.setInput('text', 'We are a consulting firm.\n- 3 days on site');
    fixture.componentRef.setInput('minuses', [
      { n: 2, quote: 'consulting firm', label: 'Consulting' },
      { n: 3, quote: '3 days on site', label: 'Commute' },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    const marks = [...element.querySelectorAll<HTMLElement>('mark.minus')];
    expect(
      marks.map((mark) => [mark.dataset['minus'], mark.dataset['label'], mark.tabIndex]),
    ).toEqual([
      ['2', 'Consulting', 0],
      ['3', 'Commute', 0],
    ]);
    expect(marks[1].textContent).toBe('3 days on site (minus: Commute)');

    expect(fixture.componentInstance.reveal(3)).toBe(true);
    expect(document.activeElement).toBe(marks[1]);
    expect(fixture.componentInstance.reveal(5)).toBe(false);
  });

  describe('with a translation', () => {
    const german = 'Wir sind eine Beratungsfirma.\n- Deutsch zwingend';
    const english = 'We are a consulting firm.\n- German required';

    beforeEach(() => localStorage.clear());

    function translated(
      translation = { sourceLanguage: 'de', targetLanguage: 'en', text: english as string | null },
    ) {
      const fixture = TestBed.createComponent(VacancyText);
      fixture.componentRef.setInput('text', german);
      fixture.componentRef.setInput('quotes', ['Deutsch zwingend']);
      fixture.componentRef.setInput('minuses', [
        { n: 2, quote: 'Beratungsfirma', label: 'Consulting' },
      ]);
      fixture.componentRef.setInput('translation', translation);
      fixture.detectChanges();
      return fixture;
    }

    function buttons(element: HTMLElement): HTMLButtonElement[] {
      return [...element.querySelectorAll<HTMLButtonElement>('.seg button')];
    }

    it('shows the English text first, unmarked, with the language of the original on the switch', () => {
      const element: HTMLElement = translated().nativeElement;

      expect(element.querySelector('.text')?.textContent).toContain('We are a consulting firm.');
      expect(element.querySelector('.text')?.getAttribute('lang')).toBe('en');
      expect(element.querySelectorAll('mark').length).toBe(0);
      expect(
        buttons(element).map((button) => [button.textContent?.trim(), button.ariaPressed]),
      ).toEqual([
        ['Original DE', 'false'],
        ['English', 'true'],
      ]);
    });

    it('names the language of the translation in the language of the interface', async () => {
      await TestBed.inject(I18n).use('ru');

      const element: HTMLElement = translated().nativeElement;

      expect(buttons(element).map((button) => button.textContent?.trim())).toEqual([
        'Оригинал DE',
        'Английский',
      ]);
      expect(element.querySelector('.seg')?.getAttribute('aria-label')).toBe('Язык текста');
    });

    function hint(quotes: string[], minusQuote: string | null): string | null | undefined {
      const fixture = translated();
      fixture.componentRef.setInput('quotes', quotes);
      fixture.componentRef.setInput(
        'minuses',
        minusQuote === null ? [] : [{ n: 2, quote: minusQuote, label: 'Consulting' }],
      );
      fixture.detectChanges();
      return fixture.nativeElement.querySelector('.hint')?.textContent;
    }

    it.each([
      { marked: 'a quote of the filter', quotes: ['Deutsch zwingend'], minusQuote: null },
      { marked: 'a quote of a minus', quotes: [], minusQuote: 'Beratungsfirma' },
    ])('says that quotes are marked with $marked in the original', ({ quotes, minusQuote }) => {
      expect(hint(quotes, minusQuote)).toBe(
        'Machine translation. Quotes are marked in the original.',
      );
    });

    it.each([
      { original: 'there is no quote', quotes: [], minusQuote: null },
      { original: 'no quote is found', quotes: ['Französisch'], minusQuote: 'Homeoffice' },
    ])('says nothing of quotes when $original', ({ quotes, minusQuote }) => {
      expect(hint(quotes, minusQuote)).toBe('Machine translation.');
    });

    it.each([
      {
        language: 'en' as const,
        plain: 'Machine translation.',
        marked: 'Machine translation. Quotes are marked in the original.',
      },
      {
        language: 'ru' as const,
        plain: 'Машинный перевод.',
        marked: 'Машинный перевод. Цитаты отмечены в оригинале.',
      },
      {
        language: 'de' as const,
        plain: 'Maschinelle Übersetzung.',
        marked: 'Maschinelle Übersetzung. Zitate sind im Original markiert.',
      },
    ])('does not say who translated, in $language', async ({ language, plain, marked }) => {
      await TestBed.inject(I18n).use(language);

      expect(hint([], null)).toBe(plain);
      expect(hint(['Deutsch zwingend'], null)).toBe(marked);
    });

    it('marks the text with the language it is shown in', () => {
      const element: HTMLElement = translated({
        sourceLanguage: 'de',
        targetLanguage: 'ru',
        text: 'Мы консалтинговая фирма.',
      }).nativeElement;

      expect(buttons(element)[1].textContent?.trim()).toBe('Russian');
      expect(element.querySelector('.text')?.getAttribute('lang')).toBe('ru');
    });

    it('switches to the marked original and remembers the choice', async () => {
      const fixture = translated();
      const element: HTMLElement = fixture.nativeElement;

      buttons(element)[0].click();
      fixture.detectChanges();
      await fixture.whenStable();

      expect(element.querySelector('.text')?.textContent).toContain('Wir sind eine');
      expect(element.querySelector('mark:not(.minus)')?.textContent).toBe('Deutsch zwingend');
      expect(TestBed.inject(TextLanguage).translated()).toBe(false);
      expect(localStorage.getItem('jobs.vacancyText.english')).toBe('false');
    });

    it('reveals a minus quote by switching to the original', async () => {
      const fixture = translated();

      expect(fixture.componentInstance.reveal(2)).toBe(true);
      fixture.detectChanges();
      await fixture.whenStable();

      const mark = fixture.nativeElement.querySelector('mark.minus');
      expect(mark?.dataset['minus']).toBe('2');
      expect(document.activeElement).toBe(mark);
      expect(fixture.componentInstance.reveal(5)).toBe(false);
    });

    it('shows no switch for a text in English', () => {
      const element: HTMLElement = translated({
        sourceLanguage: 'en',
        targetLanguage: 'en',
        text: null,
      }).nativeElement;

      expect(element.querySelector('.seg')).toBeNull();
      expect(element.querySelector('mark:not(.minus)')?.textContent).toBe('Deutsch zwingend');
    });
  });

  it('says when there is no text yet', () => {
    expect(render(null).querySelector('.text-empty')?.textContent).toContain('Not loaded yet');
  });
});
