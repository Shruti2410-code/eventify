import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink } from '@angular/router';
import { EMPTY, Observable, expand, reduce } from 'rxjs';
import { formatApiError } from '../../core/http/api-error.util';
import { PageResponse, RegistrationDto } from '../../core/models/api.models';
import { RegistrationService } from '../../core/services/registration.service';
import { ConfirmationService } from '../../shared/confirm-dialog/confirm-dialog.component';
import { formatKolkataDateTime, isAtOrAfterNow } from '../../core/util/date.util';

@Component({
  selector: 'app-my-registrations',
  imports: [
    MatTabsModule,
    MatCardModule,
    MatButtonModule,
    MatPaginatorModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './my-registrations.component.html',
  styleUrl: './my-registrations.component.scss',
})
export class MyRegistrationsComponent implements OnInit {
  private readonly registrationsApi = inject(RegistrationService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly confirmation = inject(ConfirmationService);

  readonly pageSize = 10;
  readonly loading = signal(true);
  readonly loadError = signal<string | null>(null);
  readonly actionError = signal<string | null>(null);
  readonly registrations = signal<RegistrationDto[]>([]);
  readonly cancellingId = signal<number | null>(null);
  readonly upcomingPage = signal(0);
  readonly pastPage = signal(0);
  private readonly nowMs = signal(Date.now());

  readonly upcoming = computed(() =>
    this.registrations()
      .filter((item) => Date.parse(item.event.startTime) > this.nowMs())
      .sort((a, b) => Date.parse(a.event.startTime) - Date.parse(b.event.startTime)),
  );

  readonly past = computed(() =>
    this.registrations()
      .filter((item) => Date.parse(item.event.startTime) <= this.nowMs())
      .sort((a, b) => Date.parse(b.event.startTime) - Date.parse(a.event.startTime)),
  );

  readonly upcomingPageItems = computed(() =>
    this.upcoming().slice(
      this.upcomingPage() * this.pageSize,
      (this.upcomingPage() + 1) * this.pageSize,
    ),
  );

  readonly pastPageItems = computed(() =>
    this.past().slice(this.pastPage() * this.pageSize, (this.pastPage() + 1) * this.pageSize),
  );

  ngOnInit(): void {
    this.load();
  }

  onUpcomingPage(event: PageEvent): void {
    this.upcomingPage.set(event.pageIndex);
  }

  onPastPage(event: PageEvent): void {
    this.pastPage.set(event.pageIndex);
  }

  formatDateTime(value: string): string {
    return formatKolkataDateTime(value);
  }

  canCancel(registration: RegistrationDto): boolean {
    return registration.status === 'REGISTERED' && !isAtOrAfterNow(registration.event.startTime);
  }

  async cancel(registration: RegistrationDto): Promise<void> {
    if (!this.canCancel(registration) || this.cancellingId() !== null) {
      return;
    }

    const confirmed = await this.confirmation.confirm({
      title: 'Cancel registration?',
      message: `Cancel your registration for "${registration.event.title}"? Your seat will be released.`,
      confirmLabel: 'Cancel registration',
      cancelLabel: 'Keep registration',
      destructive: true,
    });

    if (!confirmed) {
      return;
    }

    this.cancellingId.set(registration.event.id);
    this.actionError.set(null);

    this.registrationsApi.cancel(registration.event.id).subscribe({
      next: () => {
        this.cancellingId.set(null);
        this.snackBar.open('Registration cancelled.', 'Dismiss', {
          duration: 4000,
        });
        this.load();
      },
      error: (error: unknown) => {
        this.cancellingId.set(null);
        this.actionError.set(formatApiError(error));
      },
    });
  }

  retry(): void {
    this.load();
  }

  private load(): void {
    this.loading.set(true);
    this.loadError.set(null);
    this.actionError.set(null);

    this.fetchAllActive().subscribe({
      next: (registrations) => {
        this.registrations.set(registrations);
        this.nowMs.set(Date.now());
        this.upcomingPage.set(0);
        this.pastPage.set(0);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.loadError.set(formatApiError(error, 'Could not load your registrations.'));
      },
    });
  }

  /**
   * The backend exposes a paged endpoint but no upcoming/past filter and does
   * not allow sorting by event time, so all active registrations are loaded
   * and split locally into the two tabs.
   */
  private fetchAllActive(): Observable<RegistrationDto[]> {
    return this.registrationsApi.myRegistrations('REGISTERED', 0, 100).pipe(
      expand((page: PageResponse<RegistrationDto>) =>
        page.page + 1 < page.totalPages
          ? this.registrationsApi.myRegistrations('REGISTERED', page.page + 1, 100)
          : EMPTY,
      ),
      reduce(
        (all: RegistrationDto[], page: PageResponse<RegistrationDto>) => all.concat(page.content),
        [] as RegistrationDto[],
      ),
    );
  }
}
