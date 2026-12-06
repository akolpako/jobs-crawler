import { CvFinding } from '../../api/cv';
import { en } from '../../i18n/en';
import { CATALOGS, formatsIn } from '../../i18n/i18n-testing';
import { fileSize, findingLine, modelName, textPieces } from './cv-view';
import { finding } from './test-data';

const F = formatsIn('en');

function words(found: CvFinding): string {
  const line = findingLine(en, F, found);
  return [line.head, line.rest].filter(Boolean).join(' ');
}

describe('findingLine', () => {
  it.each([
    [
      finding({ key: 'extraction', severity: 'ok', level: 'full', chars: 4812 }),
      'ok',
      'Text',
      'Read in full: 4 812 characters.',
    ],
    [
      finding({
        key: 'extraction',
        severity: 'warn',
        level: 'partial',
        chars: 900,
        pagesWithoutText: [2, 3],
        unmapped: 14,
      }),
      'warn',
      'Text',
      'Read in part: 900 characters. No text on page 2 and 3. Characters it could not map: 14. An ATS loses that part.',
    ],
    [
      finding({ key: 'extraction', severity: 'fail', level: 'none', chars: 0 }),
      'fail',
      'Not read',
      'No text read. The pages are pictures: an ATS sees an empty file. Export the CV from your editor as a PDF with text, not as a scan.',
    ],
    [
      finding({ key: 'copy_protection', severity: 'warn' }),
      'warn',
      'Copy protection',
      'Copying the text is forbidden in the PDF: some ATS respect it and read nothing.',
    ],
    [
      finding({
        key: 'contacts',
        severity: 'warn',
        email: 'body',
        phone: 'header_only',
        linkedin: 'body',
      }),
      'warn',
      'Contacts',
      'Phone only in the header or footer, which many ATS skip. In the text: E-mail and LinkedIn.',
    ],
    [
      finding({
        key: 'contacts',
        severity: 'fail',
        email: 'missing',
        phone: 'missing',
        linkedin: 'body',
      }),
      'fail',
      'Contacts',
      'No e-mail and no phone in the text. In the text: LinkedIn. Not found: E-mail and Phone.',
    ],
    [
      finding({
        key: 'contacts',
        severity: 'ok',
        email: 'body',
        phone: 'body',
        linkedin: 'missing',
      }),
      'ok',
      'Contacts',
      'Contacts in the text: E-mail and Phone. Not found: LinkedIn.',
    ],
    [
      finding({
        key: 'sections',
        severity: 'ok',
        found: ['summary', 'experience', 'education', 'skills'],
      }),
      'ok',
      'Sections',
      'Standard headings: Profile, Experience, Education and Skills.',
    ],
    [
      finding({
        key: 'sections',
        severity: 'warn',
        found: ['experience'],
        missing: ['education', 'skills'],
      }),
      'warn',
      'Sections',
      'No heading Education and Skills: an ATS files your text under the headings it knows. Found: Experience.',
    ],
    [
      finding({
        key: 'dates',
        severity: 'info',
        formats: ['month_number', 'month_name'],
        descending: true,
        ranges: 3,
      }),
      'info',
      'Dates',
      '2 date formats: 03/2021 and March 2018. Dates newest first.',
    ],
    [
      finding({
        key: 'dates',
        severity: 'warn',
        formats: ['month_number'],
        descending: false,
        ranges: 3,
      }),
      'warn',
      'Dates',
      'Periods not newest first: recruiters and parsers read the top entry as your current job.',
    ],
    [
      finding({ key: 'dates', severity: 'ok', formats: ['year'], descending: true, ranges: 2 }),
      'ok',
      'Dates',
      'Dates newest first.',
    ],
    [
      finding({ key: 'length', severity: 'ok', pages: 2, words: 780 }),
      'ok',
      'Length',
      '2 pages, 780 words.',
    ],
    [
      finding({ key: 'length', severity: 'ok', pages: null, words: 780 }),
      'ok',
      'Length',
      '780 words.',
    ],
    [
      finding({ key: 'length', severity: 'warn', pages: 4, words: 1900 }),
      'warn',
      'Length',
      '4 pages, 1 900 words. Long for a CV: two pages and 1 000 words are read in full.',
    ],
    [
      finding({ key: 'fonts', severity: 'warn', fonts: ['Inter', 'Lora'] }),
      'warn',
      'Fonts',
      'Fonts not embedded: Inter and Lora. On another computer the text lays out differently.',
    ],
    [finding({ key: 'fonts', severity: 'ok' }), 'ok', 'Fonts', 'All fonts embedded.'],
    [
      finding({ key: 'pictures', severity: 'info', count: 1 }),
      'info',
      'Pictures',
      '1 picture. ATS skip pictures; text in a picture is lost.',
    ],
    [
      finding({ key: 'layout', severity: 'warn', columns: 2, tables: 0, textBoxes: 2 }),
      'warn',
      'Layout',
      '2 columns and 2 text boxes: some parsers mix the lines of columns or skip text boxes.',
    ],
    [
      finding({ key: 'layout', severity: 'ok', columns: 1, tables: 0, textBoxes: 0 }),
      'ok',
      'Layout',
      'One column, no tables and no text boxes.',
    ],
    [
      finding({ key: 'characters', severity: 'warn', examples: ['eﬃcient', 'ﬁnance'] }),
      'warn',
      'Characters',
      'Ligatures or rare bullets split words for a search: “eﬃcient”, “ﬁnance”',
    ],
    [finding({ key: 'file_size', severity: 'ok', size: 188_416 }), 'ok', 'Size', '184 KB.'],
    [
      finding({ key: 'file_size', severity: 'info', size: 3 * 1024 * 1024 }),
      'info',
      'Size',
      '3 MB: application portals often limit the file.',
    ],
    [finding({ key: 'language', severity: 'info', language: 'de' }), 'info', 'Language', 'German.'],
    [
      finding({ key: 'language', severity: 'info', language: null }),
      'info',
      'Language',
      'Language not recognised.',
    ],
  ])('says %#: %s', (found, kind, label, text) => {
    expect(findingLine(en, F, found)).toMatchObject({ kind, label });
    expect(words(found)).toBe(text);
  });

  it.each(['ru', 'de'] as const)('has words for every finding in %s', (language) => {
    const line = findingLine(
      CATALOGS[language],
      formatsIn(language),
      finding({ key: 'layout', severity: 'warn', columns: 2 }),
    );

    expect(line.label).not.toBe('layout');
    expect(line.head).toContain('2');
  });
});

describe('fileSize', () => {
  it.each([
    [512, '1 KB'],
    [188_416, '184 KB'],
    [2_516_582, '2.4 MB'],
  ])('writes %d bytes as %s', (bytes, text) => {
    expect(fileSize(en.cv, F, bytes)).toBe(text);
  });
});

describe('modelName', () => {
  it.each([
    ['claude-sonnet-5-5', 'Sonnet 5.5'],
    ['claude-haiku-5', 'Haiku 5'],
    ['gpt-local', 'gpt-local'],
  ])('names %s %s', (id, name) => {
    expect(modelName(id)).toBe(name);
  });
});

describe('textPieces', () => {
  it('keeps the characters the parser could not map apart', () => {
    expect(textPieces('Postgre�QL\tok\nx')).toEqual([
      { text: 'Postgre', lost: false },
      { text: '�', lost: true },
      { text: 'QL\tok\n', lost: false },
      { text: '', lost: true },
      { text: 'x', lost: false },
    ]);
  });

  it('gives no piece for an empty text', () => {
    expect(textPieces('')).toEqual([]);
  });
});
