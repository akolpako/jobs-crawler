import { CvFinding } from '../../api/cv';
import type { Catalog } from '../../i18n/en';
import { Formats } from '../../i18n/i18n';
import { IconKind } from '../../shared/status-icon/status-icon';

type CvWords = Catalog['cv'];
type FindingWords = CvWords['findings'];

/** A line with a status icon: the word of the icon, the bold words that say the finding, then why. */
export interface FindingLine {
  readonly kind: IconKind;
  readonly label: string;
  readonly head: string;
  readonly rest: string;
}

/** The size of a file as people read it: `184 KB`, `2.4 MB`. */
export function fileSize(w: CvWords, f: Formats, bytes: number): string {
  if (bytes < 1024 * 1024) return w.kilobytes(Math.max(1, Math.round(bytes / 1024)));
  const megabytes = new Intl.NumberFormat(f.locale, { maximumFractionDigits: 1 }).format(
    bytes / (1024 * 1024),
  );
  return w.megabytes(megabytes);
}

/** A model by its id without the family: `claude-sonnet-5-5` reads `Sonnet 5.5`; another id reads as it is. */
export function modelName(id: string): string {
  const match = /^claude-([a-z]+)-(\d+(?:-\d+)*)$/.exec(id);
  if (!match) return id;
  const [, family, version] = match;
  return `${family.charAt(0).toUpperCase()}${family.slice(1)} ${version.replace(/-/g, '.')}`;
}

/** A finding in words of the catalog; the server sends its key, severity and values, never a text. */
export function findingLine(t: Catalog, f: Formats, finding: CvFinding): FindingLine {
  const w = t.cv.findings;
  const kind: IconKind = finding.severity;
  const label = w.labels[finding.key] ?? finding.key;
  const [head, rest] = findingWords(t, f, finding);
  return {
    kind,
    label: finding.key === 'extraction' && finding.level === 'none' ? w.notRead : label,
    head,
    rest,
  };
}

function findingWords(t: Catalog, f: Formats, finding: CvFinding): readonly [string, string] {
  const w = t.cv.findings;
  switch (finding.key) {
    case 'extraction':
      return extraction(w, f, finding);
    case 'copy_protection':
      return finding.severity === 'ok' ? [w.notProtected, ''] : [w.protectedHead, w.protectedRest];
    case 'contacts':
      return contacts(w, f, finding);
    case 'sections':
      return sections(w, f, finding);
    case 'dates':
      return dates(w, f, finding);
    case 'length':
      return length(t, f, finding);
    case 'fonts':
      return finding.fonts.length === 0
        ? [w.fontsOk, '']
        : [w.fontsMissing, w.fontsMissingRest(f.list(finding.fonts))];
    case 'pictures':
      return (finding.count ?? 0) === 0
        ? [w.picturesNone, '']
        : [w.pictures(finding.count ?? 0), w.picturesRest];
    case 'layout':
      return layout(w, f, finding);
    case 'characters':
      return finding.examples.length === 0
        ? [w.charactersOk, '']
        : [w.characters, finding.examples.map((example) => `“${example}”`).join(', ')];
    case 'file_size':
      return fileSizeWords(t, f, finding);
    case 'language':
      return finding.language
        ? [w.language(f.languageName(finding.language)), '']
        : [w.languageUnknown, ''];
    default:
      return [w.labels[finding.key] ?? finding.key, ''];
  }
}

function extraction(w: FindingWords, f: Formats, finding: CvFinding): readonly [string, string] {
  const chars = finding.chars ?? 0;
  switch (finding.level) {
    case 'none':
      return [w.none, w.noneRest];
    case 'partial':
      return [
        w.partial,
        w.partialRest(chars, f.list(finding.pagesWithoutText.map(String)), finding.unmapped ?? 0),
      ];
    default:
      return [w.full, w.fullRest(chars)];
  }
}

function contacts(w: FindingWords, f: Formats, finding: CvFinding): readonly [string, string] {
  const places = { email: finding.email, phone: finding.phone, linkedin: finding.linkedin };
  const named = (place: string) =>
    f.list(
      Object.entries(places)
        .filter(([, at]) => at === place)
        .map(([name]) => w.contactNames[name] ?? name),
    );
  const inText = named('body');
  const headerOnly = named('header_only');
  const missing = named('missing');
  const found = inText ? w.inText(inText) : '';
  const lost = missing ? w.missingContacts(missing) : '';
  if (finding.severity === 'fail') return [w.noContact, [found, lost].filter(Boolean).join(' ')];
  if (headerOnly)
    return [w.headerOnly(headerOnly), [w.headerOnlyRest, found, lost].filter(Boolean).join(' ')];
  return [w.contactsOk, [inText ? `${inText}.` : '', lost].filter(Boolean).join(' ')];
}

function sections(w: FindingWords, f: Formats, finding: CvFinding): readonly [string, string] {
  const names = (keys: readonly string[]) => f.list(keys.map((key) => w.sectionNames[key] ?? key));
  if (finding.missing.length === 0 || finding.severity === 'ok') {
    return [w.sectionsOk, `${names(finding.found)}.`];
  }
  const found = finding.found.length > 0 ? ` ${w.sectionsFound(names(finding.found))}` : '';
  return [w.sectionsMissing(names(finding.missing)), `${w.sectionsMissingRest}${found}`];
}

function dates(w: FindingWords, f: Formats, finding: CvFinding): readonly [string, string] {
  if ((finding.ranges ?? 0) === 0 && finding.formats.length === 0) return [w.datesNone, ''];
  if (finding.descending === false) return [w.datesNotDescending, w.datesNotDescendingRest];
  if (finding.formats.length > 1) {
    return [
      w.datesMixed(finding.formats.length),
      `${f.list(finding.formats.map((format) => w.dateFormats[format] ?? format))}. ${w.datesOk}`,
    ];
  }
  return [w.datesOk, ''];
}

function length(t: Catalog, f: Formats, finding: CvFinding): readonly [string, string] {
  const w = t.cv.findings;
  const pages = finding.pages === null ? null : t.cv.pages(finding.pages);
  const head = w.length(pages, finding.words ?? 0);
  return finding.severity === 'ok' ? [head, ''] : [head, w.lengthLong];
}

function layout(w: FindingWords, f: Formats, finding: CvFinding): readonly [string, string] {
  const parts = [
    ...((finding.columns ?? 1) > 1 ? [w.columns(finding.columns ?? 0)] : []),
    ...((finding.tables ?? 0) > 0 ? [w.tables(finding.tables ?? 0)] : []),
    ...((finding.textBoxes ?? 0) > 0 ? [w.textBoxes(finding.textBoxes ?? 0)] : []),
  ];
  return parts.length === 0 ? [w.layoutOk, ''] : [`${f.list(parts)}:`, w.layoutRest];
}

function fileSizeWords(t: Catalog, f: Formats, finding: CvFinding): readonly [string, string] {
  const w = t.cv.findings;
  const size = fileSize(t.cv, f, finding.size ?? 0);
  return finding.severity === 'ok' ? [w.size(size), ''] : [w.sizeLarge(size), w.sizeLargeRest];
}

/** A piece of the text: as read, or a character the parser could not map. */
export interface TextPiece {
  readonly text: string;
  readonly lost: boolean;
}

/**
 * A character the parser could not map, as the server counts it: the replacement character, a private use character
 * and a control character other than a tab or a line break.
 */
function isLost(char: string): boolean {
  const code = char.codePointAt(0) ?? 0;
  if (code === 0x09 || code === 0x0a || code === 0x0d) return false;
  return (
    code === 0xfffd ||
    code <= 0x1f ||
    (code >= 0x7f && code <= 0x9f) ||
    (code >= 0xe000 && code <= 0xf8ff) ||
    code >= 0xf0000
  );
}

/** The text as read, with the characters the parser could not map apart. */
export function textPieces(text: string): TextPiece[] {
  const out: TextPiece[] = [];
  for (const char of text) {
    const lost = isLost(char);
    const last = out.at(-1);
    if (last && !lost && !last.lost) out[out.length - 1] = { text: last.text + char, lost };
    else out.push({ text: char, lost });
  }
  return out;
}
