import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { formatsIn } from '../i18n/i18n-testing';
import { fileSize } from './file-size';

describe('fileSize', () => {
  it.each([
    [512, '1 KB'],
    [188_416, '184 KB'],
    [2_516_582, '2.4 MB'],
  ])('writes %d bytes as %s', (bytes, text) => {
    expect(fileSize(en.cv, formatsIn('en'), bytes)).toBe(text);
  });

  it('writes megabytes with the decimal comma of German', () => {
    expect(fileSize(de.cv, formatsIn('de'), 1_572_864)).toBe('1,5 MB');
  });
});
