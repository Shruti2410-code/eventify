import { HttpErrorResponse } from '@angular/common/http';
import { ApiErrorBody } from '../models/api.models';

/** Reads the backend's uniform error body from an HTTP failure. */
export function getApiError(error: unknown): ApiErrorBody | null {
  if (!(error instanceof HttpErrorResponse)) {
    return null;
  }

  const body = error.error;
  if (!body || typeof body !== 'object') {
    return null;
  }

  const candidate = body as Partial<ApiErrorBody>;
  if (typeof candidate.message !== 'string' && typeof candidate.code !== 'string') {
    return null;
  }

  return candidate as ApiErrorBody;
}

/**
 * Returns a user-facing error description. Backend codes are kept visible so
 * business errors such as STUDENT_SCHEDULE_CONFLICT are unambiguous.
 */
export function formatApiError(
  error: unknown,
  fallback = 'Something went wrong. Please try again.',
): string {
  if (error instanceof HttpErrorResponse && error.status === 0) {
    return 'Unable to reach the server. Check your connection and try again.';
  }

  const apiError = getApiError(error);
  if (apiError) {
    const fieldDetails = apiError.fieldErrors?.length
      ? ` (${apiError.fieldErrors.map((item) => `${item.field}: ${item.message}`).join('; ')})`
      : '';
    const code = apiError.code ? `${apiError.code}: ` : '';
    return `${code}${apiError.message ?? 'Request failed.'}${fieldDetails}`;
  }

  return fallback;
}
