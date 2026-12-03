import { HttpErrorResponse } from '@angular/common/http';

/**
 * A message for the user from a failed request. The server answers errors as RFC 9457 problem details, whose
 * `detail` says what went wrong.
 */
export function problemMessage(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return 'Something went wrong.';
  }
  if (error.status === 0) {
    return 'The server is not reachable.';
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
  return `The server answered ${error.status} ${error.statusText}.`.trim();
}
