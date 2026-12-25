import { HttpErrorResponse } from '@angular/common/http';
import { Catalog } from '../i18n/en';

/**
 * A message for the user from a failed request. A refusal (4xx) is the `detail` of the server's RFC 9457 problem,
 * already in the main language; a fault of the server (5xx), no answer and anything else are a sentence of the
 * catalog: the English `detail` of a 500 is for the log, not for the user.
 *
 * @param words the texts of the language of the interface
 */
export function problemMessage(error: unknown, words: Catalog['problem']): string {
  if (!(error instanceof HttpErrorResponse)) {
    return words.unknown;
  }
  if (error.status === 0) {
    return words.unreachable;
  }
  if (error.status >= 500) {
    return words.serverFailed;
  }
  const body: unknown = error.error;
  if (
    typeof body === 'object' &&
    body !== null &&
    'detail' in body &&
    typeof body.detail === 'string'
  ) {
    return body.detail;
  }
  return words.answered(error.status);
}

/** The problem `type` of a name another record already goes by; its `detail` names the name. */
export const NAME_TAKEN = 'urn:jobs-crawler:problem:name-taken';

/** Whether the failed request answered a problem of this `type`. */
export function isProblemOfType(error: unknown, type: string): boolean {
  if (!(error instanceof HttpErrorResponse)) return false;
  const body: unknown = error.error;
  return typeof body === 'object' && body !== null && 'type' in body && body.type === type;
}

/** A property the server added to the problem of a failed request, such as `task`; `undefined` when it has none. */
export function problemProperty(error: unknown, name: string): unknown {
  if (!(error instanceof HttpErrorResponse)) return undefined;
  const body: unknown = error.error;
  return typeof body === 'object' && body !== null
    ? (body as Readonly<Record<string, unknown>>)[name]
    : undefined;
}
