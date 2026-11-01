import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ClubDto } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class ClubService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}/clubs`;

  list(): Observable<ClubDto[]> {
    return this.http.get<ClubDto[]>(this.apiUrl);
  }
}
