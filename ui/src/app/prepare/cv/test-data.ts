import { Cv, CvAdvice, CvFinding, CvResponse, CvReview } from '../../api/cv';

/** A finding with every value empty but its key and severity. */
export function finding(
  values: Partial<CvFinding> & Pick<CvFinding, 'key' | 'severity'>,
): CvFinding {
  return {
    chars: null,
    columns: null,
    count: null,
    descending: null,
    email: null,
    examples: [],
    fonts: [],
    formats: [],
    found: [],
    keywords: [],
    language: null,
    level: null,
    linkedin: null,
    missing: [],
    pages: null,
    pagesWithoutText: [],
    phone: null,
    ranges: null,
    size: null,
    source: null,
    tables: null,
    textBoxes: null,
    unmapped: null,
    vacancyLanguage: null,
    words: null,
    ...values,
  };
}

export const NOT_ASKED: CvReview = {
  state: 'none',
  runId: null,
  at: null,
  by: null,
  model: null,
  costUsd: null,
  reason: null,
  recommendations: [],
};

export const REVIEWED: CvReview = {
  state: 'done',
  runId: 'run-1',
  at: '2026-12-06T09:00:00Z',
  by: 'built_in',
  model: 'claude-sonnet-5-5',
  costUsd: 0.04,
  reason: null,
  recommendations: [
    {
      area: 'headline',
      priority: 'high',
      cvQuote: 'Software Engineer with a passion for clean code',
      problem: 'The headline names no level and no field.',
      suggestion: 'Name the role you apply for and your strongest area.',
    },
    {
      area: 'layout',
      priority: 'low',
      cvQuote: '',
      problem: 'The left column holds the contacts.',
      suggestion: 'One column keeps the order a parser reads the same as yours.',
    },
  ],
};

export const CAN_RUN: CvAdvice = { canRun: true, blockedBy: null, estimateUsd: 0.04 };

/** The CV of an invented person, read in full, its general recommendations done. */
export function storedCv(values: Partial<Cv> = {}): Cv {
  return {
    cvId: 'cv-1',
    fileName: 'CV_Mira_Beispiel.pdf',
    format: 'pdf',
    size: 188_416,
    pages: 2,
    words: 780,
    language: 'en',
    uploadedAt: '2026-12-04T10:00:00Z',
    version: 3,
    findings: [
      finding({ key: 'extraction', severity: 'ok', level: 'full', chars: 4812 }),
      finding({
        key: 'contacts',
        severity: 'warn',
        email: 'body',
        phone: 'header_only',
        linkedin: 'body',
      }),
    ],
    review: REVIEWED,
    ...values,
  };
}

export function cvResponse(cv: Cv | null = storedCv(), advice: CvAdvice = CAN_RUN): CvResponse {
  return { cv, advice };
}
