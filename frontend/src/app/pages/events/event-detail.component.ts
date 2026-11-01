import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { formatApiError } from '../../core/http/api-error.util';
import { EventDto } from '../../core/models/api.models';
import { EventService } from '../../core/services/event.service';
import { RegistrationService } from '../../core/services/registration.service';
import { ConfirmationService } from '../../shared/confirm-dialog/confirm-dialog.component';
import { formatKolkataDateTime, isAtOrAfterNow } from '../../core/util/date.util';

type ActionState = 'register' | 'cancel' | null;

@Component({
  selector: 'app-event-detail',
  imports: [MatCardModule, MatButtonModule, MatProgressSpinnerModule, RouterLink],
  templateUrl: './event-detail.component.html',
  styleUrl: './event-detail.component.scss',
})
export class EventDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly eventsApi = inject(EventService);
  private readonly registrationsApi = inject(RegistrationService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly confirmation = inject(ConfirmationService);

  readonly loading = signal(true);
  readonly pageError = signal<string | null>(null);
  readonly actionError = signal<string | null>(null);
  readonly event = signal<EventDto | null>(null);
  readonly actionState = signal<ActionState>(null);

  readonly canRegister = computed(() => {
    const event = this.event();
    return (
      event !== null &&
      event.status === 'PUBLISHED' &&
      event.registrationOpen &&
      event.myRegistrationStatus !== 'REGISTERED' &&
      event.registeredCount < event.capacity &&
      !isAtOrAfterNow(event.registrationDeadline) &&
      !isAtOrAfterNow(event.startTime)
    );
  });

  readonly registrationDisabledReason = computed<string | null>(() => {
    const event = this.event();
    if (!event) {
      return null;
    }
    if (event.status !== 'PUBLISHED') {
      return 'Registration is closed because this event is not open for registration.';
    }
    if (event.myRegistrationStatus === 'REGISTERED') {
      return 'You are already registered for this event.';
    }
    if (event.registeredCount >= event.capacity) {
      return 'This event is full.';
    }
    if (isAtOrAfterNow(event.registrationDeadline)) {
      return 'The registration deadline has passed.';
    }
    if (isAtOrAfterNow(event.startTime)) {
      return 'Registration is closed because the event has started.';
    }
    if (!event.registrationOpen) {
      return 'Registration is closed.';
    }
    return null;
  });

  readonly canCancel = computed(() => {
    const event = this.event();
    return (
      event !== null &&
      event.myRegistrationStatus === 'REGISTERED' &&
      !isAtOrAfterNow(event.startTime)
    );
  });

  readonly cancelDisabledReason = computed<string | null>(() => {
    const event = this.event();
    if (!event) {
      return null;
    }
    if (event.myRegistrationStatus !== 'REGISTERED') {
      return 'You do not have an active registration to cancel.';
    }
    if (isAtOrAfterNow(event.startTime)) {
      return 'Cancellation closes when the event starts.';
    }
    return null;
  });

  private eventId = 0;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.loading.set(false);
      this.pageError.set('Invalid event id.');
      return;
    }

    this.eventId = id;
    this.loadEvent();
  }

  register(): void {
    if (!this.canRegister() || this.actionState() !== null) {
      return;
    }

    this.actionState.set('register');
    this.actionError.set(null);

    this.registrationsApi.register(this.eventId).subscribe({
      next: () => {
        this.actionState.set(null);
        this.snackBar.open('Registration confirmed.', 'Dismiss', {
          duration: 4000,
        });
        this.loadEvent(false);
      },
      error: (error: unknown) => {
        this.actionState.set(null);
        this.actionError.set(formatApiError(error));
      },
    });
  }

  async cancelRegistration(): Promise<void> {
    if (!this.canCancel() || this.actionState() !== null) {
      return;
    }

    const confirmed = await this.confirmation.confirm({
      title: 'Cancel registration?',
      message:
        'Your seat will be released. You can register again before the deadline if seats remain.',
      confirmLabel: 'Cancel registration',
      cancelLabel: 'Keep registration',
      destructive: true,
    });

    if (!confirmed) {
      return;
    }

    this.actionState.set('cancel');
    this.actionError.set(null);

    this.registrationsApi.cancel(this.eventId).subscribe({
      next: () => {
        this.actionState.set(null);
        this.snackBar.open('Registration cancelled.', 'Dismiss', {
          duration: 4000,
        });
        this.loadEvent(false);
      },
      error: (error: unknown) => {
        this.actionState.set(null);
        this.actionError.set(formatApiError(error));
      },
    });
  }

  formatDateTime(value: string): string {
    return formatKolkataDateTime(value);
  }

  seatsLeft(event: EventDto): number {
    return Math.max(0, event.capacity - event.registeredCount);
  }

  retry(): void {
    if (this.eventId > 0) {
      this.loadEvent();
    }
  }

  private loadEvent(showSpinner = true): void {
    if (showSpinner) {
      this.loading.set(true);
    }
    this.pageError.set(null);

    this.eventsApi.get(this.eventId).subscribe({
      next: (event) => {
        this.event.set(event);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        const message = formatApiError(error, 'Could not load this event.');
        if (showSpinner) {
          this.pageError.set(message);
        } else {
          this.actionError.set(message);
        }
      },
    });
  }
}
