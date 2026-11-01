import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { EventDto, EventListParams, PageResponse } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class EventService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}/events`;

  list(params: EventListParams): Observable<PageResponse<EventDto>> {
    let httpParams = new HttpParams()
      .set('page', params.page)
      .set('size', params.size)
      .set('sort', params.sort ?? 'startTime,asc');

    if (params.q) {
      httpParams = httpParams.set('q', params.q);
    }
    if (params.clubId != null) {
      httpParams = httpParams.set('clubId', params.clubId);
    }
    if (params.category) {
      httpParams = httpParams.set('category', params.category);
    }
    if (params.venueId != null) {
      httpParams = httpParams.set('venueId', params.venueId);
    }
    if (params.from) {
      httpParams = httpParams.set('from', params.from);
    }
    if (params.to) {
      httpParams = httpParams.set('to', params.to);
    }
    if (params.upcoming) {
      httpParams = httpParams.set('upcoming', true);
    }

    return this.http.get<PageResponse<EventDto>>(this.apiUrl, {
      params: httpParams,
    });
  }

  get(id: number): Observable<EventDto> {
    return this.http.get<EventDto>(`${this.apiUrl}/${id}`);
  }
}
