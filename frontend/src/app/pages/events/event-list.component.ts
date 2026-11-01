import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { formatApiError } from '../../core/http/api-error.util';
import { ClubDto, EventCategory, EventDto, PageResponse } from '../../core/models/api.models';
import { ClubService } from '../../core/services/club.service';
import { EventService } from '../../core/services/event.service';
import {
  formatKolkataDateTime,
  kolkataEndOfDayIso,
  kolkataStartOfDayIso,
} from '../../core/util/date.util';

@Component({
  selector: 'app-event-list',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatCheckboxModule,
    MatButtonModule,
    MatPaginatorModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './event-list.component.html',
  styleUrl: './event-list.component.scss',
})
export class EventListComponent implements OnInit {
  private readonly eventsApi = inject(EventService);
  private readonly clubsApi = inject(ClubService);
  private readonly fb = inject(FormBuilder);

  readonly pageSize = 10;
  readonly pageIndex = signal(0);
  readonly loading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly pageData = signal<PageResponse<EventDto> | null>(null);
  readonly clubs = signal<ClubDto[]>([]);
  readonly clubsError = signal<string | null>(null);

  readonly categories: { value: EventCategory; label: string }[] = [
    { value: 'TECHNICAL', label: 'Technical' },
    { value: 'CULTURAL', label: 'Cultural' },
    { value: 'SPORTS', label: 'Sports' },
    { value: 'WORKSHOP', label: 'Workshop' },
    { value: 'SEMINAR', label: 'Seminar' },
    { value: 'OTHER', label: 'Other' },
  ];

  readonly totalElements = computed(() => this.pageData()?.totalElements ?? 0);

  readonly form = this.fb.nonNullable.group({
    q: ['', [Validators.maxLength(150)]],
    clubId: this.fb.control<number | null>(null),
    category: this.fb.control<EventCategory | ''>(''),
    from: [''],
    to: [''],
    upcoming: [false],
  });

  ngOnInit(): void {
    this.loadClubs();
    this.loadEvents();
  }

  applyFilters(): void {
    this.pageIndex.set(0);
    this.loadEvents();
  }

  resetFilters(): void {
    this.form.reset({
      q: '',
      clubId: null,
      category: '',
      from: '',
      to: '',
      upcoming: false,
    });
    this.pageIndex.set(0);
    this.loadEvents();
  }

  onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.loadEvents();
  }

  categoryLabel(category: EventCategory): string {
    return this.categories.find((item) => item.value === category)?.label ?? category;
  }

  formatDateTime(value: string): string {
    return formatKolkataDateTime(value);
  }

  seatsLeft(event: EventDto): number {
    return Math.max(0, event.capacity - event.registeredCount);
  }

  private loadClubs(): void {
    this.clubsError.set(null);
    this.clubsApi.list().subscribe({
      next: (clubs) => this.clubs.set(clubs),
      error: (error: unknown) => {
        this.clubsError.set(formatApiError(error, 'Could not load clubs.'));
      },
    });
  }

  private loadEvents(): void {
    const value = this.form.getRawValue();
    if (value.from && value.to && value.from > value.to) {
      this.loading.set(false);
      this.errorMessage.set('The from date must be on or before the to date.');
      this.pageData.set(null);
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    const from = kolkataStartOfDayIso(value.from);
    const to = kolkataEndOfDayIso(value.to);

    this.eventsApi
      .list({
        q: value.q.trim() || undefined,
        clubId: value.clubId ?? undefined,
        category: value.category || undefined,
        from: from ?? undefined,
        to: to ?? undefined,
        upcoming: value.upcoming,
        page: this.pageIndex(),
        size: this.pageSize,
        sort: 'startTime,asc',
      })
      .subscribe({
        next: (response) => {
          this.pageData.set(response);
          this.loading.set(false);
        },
        error: (error: unknown) => {
          this.loading.set(false);
          this.errorMessage.set(formatApiError(error, 'Could not load events. Please try again.'));
        },
      });
  }
}
