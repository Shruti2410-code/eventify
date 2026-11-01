import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { PageResponse, RegistrationDto, RegistrationStatus } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class RegistrationService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}`;

  register(eventId: number): Observable<RegistrationDto> {
    return this.http.post<RegistrationDto>(`${this.apiUrl}/events/${eventId}/register`, {});
  }

  cancel(eventId: number): Observable<RegistrationDto> {
    return this.http.delete<RegistrationDto>(`${this.apiUrl}/events/${eventId}/register`);
  }

  myRegistrations(
    status: RegistrationStatus | null,
    page: number,
    size: number,
  ): Observable<PageResponse<RegistrationDto>> {
    let params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('sort', 'registeredAt,desc');

    if (status) {
      params = params.set('status', status);
    }

    return this.http.get<PageResponse<RegistrationDto>>(`${this.apiUrl}/me/registrations`, {
      params,
    });
  }
}
