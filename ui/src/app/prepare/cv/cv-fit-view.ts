import { CvFinding } from '../../api/cv';
import type { Catalog } from '../../i18n/en';
import { Formats } from '../../i18n/i18n';
import { FindingLine } from './cv-view';

/** The language and the headline of the CV against a vacancy, as lines with a status icon; the words stand apart. */
export function fitLines(t: Catalog, f: Formats, findings: readonly CvFinding[]): FindingLine[] {
  return findings.flatMap((finding) => {
    switch (finding.key) {
      case 'language_match':
        return [languageLine(t, f, finding)];
      case 'headline':
        return finding.role?.trim() ? [headlineLine(t, finding)] : [];
      default:
        return [];
    }
  });
}

function languageLine(t: Catalog, f: Formats, finding: CvFinding): FindingLine {
  const w = t.prepare.fit;
  const label = t.cv.findings.labels['language_match'];
  const vacancy = finding.vacancyLanguage;
  const cv = finding.language;
  if (!vacancy || !cv)
    return { key: finding.key, kind: 'info', label, head: w.languageUnknown, rest: '' };
  if (vacancy === cv)
    return {
      key: finding.key,
      kind: 'ok',
      label,
      head: w.languageSame(f.languageName(cv)),
      rest: '',
    };
  return {
    key: finding.key,
    kind: 'info',
    label,
    head: w.languageOther(f.languageName(vacancy), f.languageName(cv)),
    rest: '',
  };
}

function headlineLine(t: Catalog, finding: CvFinding): FindingLine {
  const w = t.prepare.fit;
  const label = t.cv.findings.labels['headline'];
  return finding.severity === 'ok'
    ? { key: finding.key, kind: 'ok', label, head: w.headlineNamed, rest: '' }
    : {
        key: finding.key,
        kind: 'info',
        label,
        head: w.headlineMissing,
        rest: w.headlineRole(finding.role ?? ''),
      };
}
