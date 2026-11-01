import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { roleGuard } from './core/guards/role.guard';
import { ShellComponent } from './layout/shell.component';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('./pages/login/login.component').then((module) => module.LoginComponent),
    title: 'Sign in · Eventify',
  },
  {
    path: 'register',
    loadComponent: () =>
      import('./pages/register/register.component').then((module) => module.RegisterComponent),
    title: 'Register · Eventify',
  },
  {
    path: 'verify/:code',
    loadComponent: () =>
      import('./pages/verify/verify.component').then((module) => module.VerifyComponent),
    title: 'Verify certificate · Eventify',
  },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () =>
          import('./pages/redirect/redirect.component').then((module) => module.RedirectComponent),
      },
      {
        path: 'events',
        canActivate: [roleGuard(['STUDENT'])],
        loadComponent: () =>
          import('./pages/events/event-list.component').then((module) => module.EventListComponent),
        title: 'Events · Eventify',
      },
      {
        path: 'events/:id',
        canActivate: [roleGuard(['STUDENT'])],
        loadComponent: () =>
          import('./pages/events/event-detail.component').then(
            (module) => module.EventDetailComponent,
          ),
        title: 'Event details · Eventify',
      },
      {
        path: 'my/registrations',
        canActivate: [roleGuard(['STUDENT'])],
        loadComponent: () =>
          import('./pages/registrations/my-registrations.component').then(
            (module) => module.MyRegistrationsComponent,
          ),
        title: 'My registrations · Eventify',
      },
      {
        path: 'attendance/scan',
        canActivate: [roleGuard(['STUDENT'])],
        loadComponent: () =>
          import('./pages/attendance/attendance-scan.component').then(
            (module) => module.AttendanceScanComponent,
          ),
        title: 'Scan attendance · Eventify',
      },
      {
        path: 'my/certificates',
        canActivate: [roleGuard(['STUDENT'])],
        loadComponent: () =>
          import('./pages/certificates/my-certificates.component').then(
            (module) => module.MyCertificatesComponent,
          ),
        title: 'My certificates · Eventify',
      },
      {
        path: 'admin',
        canActivate: [roleGuard(['CLUB_ADMIN', 'SUPER_ADMIN'])],
        loadComponent: () =>
          import('./pages/admin/admin-placeholder.component').then(
            (module) => module.AdminPlaceholderComponent,
          ),
        title: 'Admin · Eventify',
      },
    ],
  },
  {
    path: '**',
    loadComponent: () =>
      import('./pages/redirect/redirect.component').then((module) => module.RedirectComponent),
  },
];
