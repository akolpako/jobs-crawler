import { type APIRequestContext } from '@playwright/test';
import { expect, SERVER } from './fixtures';
import { inventedPdf } from './invented-pdf';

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

export const PDF = { name: FILE_NAME, mimeType: 'application/pdf', buffer: inventedPdf(CV_LINES) };

export async function saveKey(request: APIRequestContext, key: string): Promise<void> {
  expect((await request.put(`${SERVER}/api/model/key`, { data: { key } })).ok()).toBe(true);
}

/** Changes the stored plan of the AI tasks: the switches of the stages and the choice of a task. */
export async function storePlan(
  request: APIRequestContext,
  change: { evaluate?: 'api' | 'agent'; prepare?: 'api' | 'agent'; off?: string },
): Promise<void> {
  const stored = await (await request.get(`${SERVER}/api/model/plan`)).json();
  const { off, ...stages } = change;
  const tasks = stored.tasks.map((task: { task: string }) =>
    task.task === off ? { task: task.task, choice: 'off' } : task,
  );
  const response = await request.put(`${SERVER}/api/model/plan`, {
    data: { ...stored, ...stages, tasks },
  });
  expect(response.ok()).toBe(true);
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
