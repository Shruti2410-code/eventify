import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { Role } from '../models/api.models';

/** Allows the route only for the listed roles, redirecting others to their home. */
export function roleGuard(roles: Role[]): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    const user = auth.currentUser();

    if (!user) {
      return router.parseUrl('/login');
    }

    if (roles.includes(user.role)) {
      return true;
    }

    return router.parseUrl(auth.homeRoute());
  };
}
