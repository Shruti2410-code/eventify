import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessionStore } from '../auth/session.store';
import { TokenStorageService } from '../auth/token-storage.service';
import { formatApiError } from './api-error.util';
import { SILENT_ERROR } from './silent-error.token';

const AUTH_ENDPOINTS = ['/auth/login', '/auth/register'];

/**
 * Shows the backend error message in a Material snackbar and clears the
 * session (redirecting to /login) when a protected request returns 401.
 */
export const errorInterceptor: HttpInterceptorFn = (request, next) => {
  const snackBar = inject(MatSnackBar);
  const router = inject(Router);
  const session = inject(SessionStore);
  const tokenStorage = inject(TokenStorageService);

  return next(request).pipe(
    catchError((error: unknown) => {
      const silent = request.context.get(SILENT_ERROR);
      const isAuthEndpoint = AUTH_ENDPOINTS.some((path) => request.url.includes(path));

      if (error instanceof HttpErrorResponse && error.status === 401) {
        tokenStorage.clear();
        session.clear();

        if (!silent) {
          snackBar.open(
            isAuthEndpoint
              ? formatApiError(error)
              : 'Your session has expired. Please log in again.',
            'Dismiss',
            {
              duration: 6000,
              panelClass: 'error-snackbar',
            },
          );
        }

        if (!silent && !isAuthEndpoint && !router.url.startsWith('/login')) {
          void router.navigate(['/login']);
        }

        return throwError(() => error);
      }

      if (!silent) {
        snackBar.open(formatApiError(error), 'Dismiss', {
          duration: 6000,
          panelClass: 'error-snackbar',
        });
      }

      return throwError(() => error);
    }),
  );
};
