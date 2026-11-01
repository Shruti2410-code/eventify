import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ActivatedRoute } from '@angular/router';
import { formatApiError } from '../../core/http/api-error.util';
import { VerifyCertificateResponse } from '../../core/models/api.models';
import { CertificateService } from '../../core/services/certificate.service';
import { formatKolkataDate, formatKolkataDateTime } from '../../core/util/date.util';

type VerificationVerdict = 'VALID' | 'REVOKED' | 'INVALID';

@Component({
  selector: 'app-verify',
  imports: [MatCardModule, MatButtonModule, MatProgressSpinnerModule],
  templateUrl: './verify.component.html',
  styleUrl: './verify.component.scss',
})
export class VerifyComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly certificates = inject(CertificateService);

  readonly loading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly result = signal<VerifyCertificateResponse | null>(null);

  readonly verdict = computed<VerificationVerdict | null>(() => {
    const result = this.result();
    if (!result) {
      return null;
    }
    if (!result.valid) {
      return 'INVALID';
    }
    if (result.status === 'REVOKED') {
      return 'REVOKED';
    }
    if (result.status === 'ISSUED') {
      return 'VALID';
    }
    return 'INVALID';
  });

  readonly verdictTitle = computed(() => {
    switch (this.verdict()) {
      case 'VALID':
        return 'VALID';
      case 'REVOKED':
        return 'REVOKED';
      case 'INVALID':
        return 'INVALID';
      default:
        return '';
    }
  });

  private code = '';
  private signature: string | null = null;

  ngOnInit(): void {
    this.code = this.route.snapshot.paramMap.get('code') ?? '';
    this.signature = this.route.snapshot.queryParamMap.get('sig');
    this.verify();
  }

  verify(): void {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.result.set(null);

    this.certificates.verify(this.code, this.signature).subscribe({
      next: (response) => {
        this.result.set(response);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.errorMessage.set(formatApiError(error, 'Certificate verification failed.'));
      },
    });
  }

  formatDate(value: string | null): string {
    return formatKolkataDate(value);
  }

  formatDateTime(value: string | null): string {
    return formatKolkataDateTime(value);
  }
}
