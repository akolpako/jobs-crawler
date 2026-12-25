import { Cv, CvAdvice, CvFinding, CvFit, CvFitCall, CvResponse, CvReview } from '../../api/cv';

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
    role: null,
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
  provider: null,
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
  provider: 'anthropic',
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

export const CAN_RUN: CvAdvice = {
  canRun: true,
  blockedBy: null,
  provider: 'anthropic',
  estimateUsd: 0.04,
};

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

/** The CV against a vacancy: two words of the vacancy, one of them in the CV, both in English, the role named. */
export function cvFit(values: Partial<CvFit> = {}): CvFit {
  return {
    cv: true,
    text: true,
    findings: [
      finding({
        key: 'keywords',
        severity: 'info',
        source: 'shape',
        keywords: [
          { term: 'Kafka', importance: null, found: true },
          { term: 'Terraform', importance: null, found: false },
        ],
      }),
      finding({ key: 'language_match', severity: 'ok', vacancyLanguage: 'en', language: 'en' }),
      finding({ key: 'headline', severity: 'ok', role: 'Java Engineer' }),
    ],
    fit: { ...FIT_NOT_ASKED },
    advice: CAN_RUN,
    ...values,
  };
}

export const FIT_NOT_ASKED: CvFitCall = {
  state: 'none',
  runId: null,
  at: null,
  by: null,
  model: null,
  provider: null,
  costUsd: null,
  reason: null,
  keywords: [],
  recommendations: [],
};
