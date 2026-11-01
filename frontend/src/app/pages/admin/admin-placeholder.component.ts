import { Component, inject } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-admin-placeholder',
  imports: [MatCardModule],
  template: `
    <div class="page-header">
      <div>
        <h1>Admin area</h1>
        <p class="muted">Signed in as {{ user()?.name }} ({{ user()?.role }}).</p>
      </div>
    </div>

    <mat-card appearance="outlined" class="placeholder-card">
      <mat-card-content>
        <h2>Admin tools are coming in Phase 9</h2>
        <p>
          Event management, venue availability, attendance QR and certificate administration will be
          added here in the admin phase.
        </p>
      </mat-card-content>
    </mat-card>
  `,
  styles: [
    `
      .placeholder-card {
        padding: 16px;
      }

      h2 {
        margin-top: 0;
      }
    `,
  ],
})
export class AdminPlaceholderComponent {
  readonly user = inject(AuthService).currentUser;
}
