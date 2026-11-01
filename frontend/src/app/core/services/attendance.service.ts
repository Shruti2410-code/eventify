import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AttendanceDto } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class AttendanceService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}/attendance`;

  mark(token: string): Observable<AttendanceDto> {
    return this.http.post<AttendanceDto>(`${this.apiUrl}/mark`, { token });
  }
}
