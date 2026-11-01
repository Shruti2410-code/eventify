import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CertificateDto, PageResponse, VerifyCertificateResponse } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class CertificateService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiBaseUrl}`;

  myCertificates(page: number, size: number): Observable<PageResponse<CertificateDto>> {
    const params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('sort', 'issuedAt,desc');

    return this.http.get<PageResponse<CertificateDto>>(`${this.apiUrl}/me/certificates`, {
      params,
    });
  }

  download(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.apiUrl}/certificates/${id}/download`, {
      observe: 'response',
      responseType: 'blob',
    });
  }

  verify(code: string, signature: string | null): Observable<VerifyCertificateResponse> {
    let params = new HttpParams();
    if (signature) {
      params = params.set('sig', signature);
    }

    return this.http.get<VerifyCertificateResponse>(
      `${this.apiUrl}/public/certificates/verify/${encodeURIComponent(code)}`,
      { params },
    );
  }
}
