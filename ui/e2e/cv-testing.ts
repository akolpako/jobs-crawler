import { type APIRequestContext } from '@playwright/test';
import { expect, SERVER } from './fixtures';

/**
 * The CV of the end-to-end tests: the server reads an invented PDF built here, checks it without a model and asks the
 * provider of the end-to-end server (`E2eModelClient`) for recommendations; nothing leaves the machine.
 */
export const KEY = 'sk-ant-e2e-invented-0000-Xq7d';
/** A key the provider of the end-to-end server answers with its rate limit. */
export const BUSY_KEY = 'sk-ant-e2e-invented-0000-busy';
export const FILE_NAME = 'CV_Mira_Beispiel.pdf';

export const CV_LINES = [
  'Mira Beispiel',
  'Software Engineer with a passion for clean code',
  'mira.beispiel@example.com',
  'PROFILE',
  'Backend engineer with nine years on the JVM, the last four in payments.',
  'EXPERIENCE',
  'Senior Software Engineer, Halvorsen Logistics AG, 03/2021 - present',
  'Designed the event model of the billing platform.',
  'Software Engineer, Brennwald Insurance, 03/2018 - 02/2021',
  'EDUCATION',
  'MSc Computer Science, Example University, 2016',
  'SKILLS',
  'Java, Spring, Kafka, PostgreSQL',
];

/** A one-page PDF of `lines` in Helvetica, written byte by byte so the test needs no file of its own. */
export function inventedPdf(lines: readonly string[]): Buffer {
  const text = lines.map((line) => `(${line}) '`).join(' ');
  const content = `BT /F1 11 Tf 72 760 Td 15 TL ${text} ET`;
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    `<< /Length ${content.length} >>\nstream\n${content}\nendstream`,
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = objects.map((object, at) => {
    const offset = pdf.length;
    pdf += `${at + 1} 0 obj\n${object}\nendobj\n`;
    return offset;
  });
  const xref = pdf.length;
  const entries = offsets.map((offset) => `${String(offset).padStart(10, '0')} 00000 n \n`);
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n${entries.join('')}`;
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return Buffer.from(pdf, 'latin1');
}

export const PDF = { name: FILE_NAME, mimeType: 'application/pdf', buffer: inventedPdf(CV_LINES) };

export async function saveKey(request: APIRequestContext, key: string): Promise<void> {
  expect((await request.put(`${SERVER}/api/model/key`, { data: { key } })).ok()).toBe(true);
}

/** The CV as changed in another tab: another file than {@link PDF}. */
export const CHANGED_PDF = { ...PDF, buffer: inventedPdf([...CV_LINES, 'Kubernetes']) };

/** What another tab does: uploads a CV through the API, as the first one or over `version`. */
export async function uploadElsewhere(
  request: APIRequestContext,
  version?: number,
  file = PDF,
): Promise<number> {
  const query = version === undefined ? '' : `?version=${version}`;
  const response = await request.post(`${SERVER}/api/cv${query}`, { multipart: { file } });
  expect(response.ok()).toBe(true);
  return (await response.json()).cv.version;
}
