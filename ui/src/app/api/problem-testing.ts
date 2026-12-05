import { TestRequest } from '@angular/common/http/testing';
import { Schemas } from './schemas';

const TITLES = {
  400: 'Bad Request',
  404: 'Not Found',
  409: 'Conflict',
  503: 'Service Unavailable',
} as const;

/**
 * Answers a request the way the server answers an error: an RFC 9457 problem as `application/problem+json`, with
 * the fields Spring's `ProblemDetail` writes and any extra `properties` (`runIds` of a running collection).
 */
export function flushProblem(
  request: TestRequest,
  status: keyof typeof TITLES,
  detail: string,
  properties: Record<string, unknown> = {},
): void {
  const title = TITLES[status];
  request.flush(
    {
      type: 'about:blank',
      title,
      status,
      detail,
      instance: request.request.url,
      ...properties,
    } satisfies Schemas['ProblemDetail'],
    { status, statusText: title, headers: { 'Content-Type': 'application/problem+json' } },
  );
}
