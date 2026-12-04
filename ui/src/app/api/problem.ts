import { HttpErrorResponse } from '@angular/common/http';
import { Catalog, en } from '../i18n/en';

/**
 * A message for the user from a failed request. A refusal (4xx) is the `detail` of the server's RFC 9457 problem,
 * already in the main language; a fault of the server (5xx), no answer and anything else are a sentence of the
 * catalog: the English `detail` of a 500 is for the log, not for the user.
 *
 * @param words the texts of the language of the interface
 */
export function problemMessage(error: unknown, words: Catalog['problem'] = en.problem): string {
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
