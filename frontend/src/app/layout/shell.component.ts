import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';

interface NavItem {
  label: string;
  path: string;
  exact: boolean;
}

@Component({
  selector: 'app-shell',
  imports: [
    MatToolbarModule,
    MatButtonModule,
    MatMenuModule,
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
  ],
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss',
})
export class ShellComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly currentUser = this.auth.currentUser;
  readonly userName = computed(() => this.currentUser()?.name ?? '');
  readonly roleLabel = computed(() => {
    switch (this.currentUser()?.role) {
      case 'SUPER_ADMIN':
        return 'Super admin';
      case 'CLUB_ADMIN':
        return 'Club admin';
      case 'STUDENT':
        return 'Student';
      default:
        return '';
    }
  });

  readonly navItems = computed<NavItem[]>(() => {
    switch (this.currentUser()?.role) {
      case 'STUDENT':
        return [
          { label: 'Events', path: '/events', exact: false },
          { label: 'My registrations', path: '/my/registrations', exact: true },
          { label: 'Scan attendance', path: '/attendance/scan', exact: true },
          { label: 'My certificates', path: '/my/certificates', exact: true },
        ];
      case 'CLUB_ADMIN':
      case 'SUPER_ADMIN':
        return [{ label: 'Admin', path: '/admin', exact: true }];
      default:
        return [];
    }
  });

  logout(): void {
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }
}
