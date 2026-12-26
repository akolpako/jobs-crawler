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

interface Plan {
  evaluate: string;
  prepare: string;
  limits: { vacanciesPerStage: number; costUsd: number };
  tasks: { task: string; choice: string; tier: string | null; model: string | null }[];
}

export async function storedPlan(request: APIRequestContext): Promise<Plan> {
  return (await request.get(`${SERVER}/api/model/plan`)).json();
}

/** Stores the plan of the AI tasks with what `change` gives for the stored one. */
export async function changePlan(
  request: APIRequestContext,
  change: (stored: Plan) => object,
): Promise<void> {
  const stored = await storedPlan(request);
  const data = { ...stored, ...change(stored) };
  expect((await request.put(`${SERVER}/api/model/plan`, { data })).ok()).toBe(true);
}

export async function storeKey(request: APIRequestContext, key: string): Promise<void> {
  const response = await request.put(`${SERVER}/api/model/providers/anthropic`, { data: { key } });
  expect(response.ok()).toBe(true);
}

export function balanced({ tasks }: Plan): object {
  return { tasks: tasks.map((task) => ({ ...task, choice: 'preset', tier: 'balanced' })) };
}

/** Stores the key; while no task has a model, every task follows Balanced then. */
export async function saveKey(request: APIRequestContext, key: string): Promise<void> {
  await storeKey(request, key);
  const { tasks } = await storedPlan(request);
  if (tasks.every((task) => task.choice === 'unset' || task.choice === 'off')) {
    await changePlan(request, balanced);
  }
}

/** Changes the stored plan of the AI tasks: the switches of the stages and the choice of a task. */
export async function storePlan(
  request: APIRequestContext,
  change: { evaluate?: 'api' | 'agent'; prepare?: 'api' | 'agent'; off?: string },
): Promise<void> {
  const { off, ...stages } = change;
  await changePlan(request, ({ tasks }) => ({
    ...stages,
    tasks: tasks.map((task) => (task.task === off ? { task: task.task, choice: 'off' } : task)),
  }));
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
