import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { formatApiError } from '../../core/http/api-error.util';
import { CertificateDto, PageResponse } from '../../core/models/api.models';
import { CertificateService } from '../../core/services/certificate.service';
import { formatKolkataDateTime } from '../../core/util/date.util';

@Component({
  selector: 'app-my-certificates',
  imports: [MatCardModule, MatButtonModule, MatPaginatorModule, MatProgressSpinnerModule],
  templateUrl: './my-certificates.component.html',
  styleUrl: './my-certificates.component.scss',
})
export class MyCertificatesComponent implements OnInit {
  private readonly certificatesApi = inject(CertificateService);
  private readonly snackBar = inject(MatSnackBar);

  readonly pageSize = 10;
  readonly pageIndex = signal(0);
  readonly loading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly pageData = signal<PageResponse<CertificateDto> | null>(null);
  readonly downloadingId = signal<number | null>(null);

  ngOnInit(): void {
    this.load();
  }

  onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.load();
  }

  formatDateTime(value: string): string {
    return formatKolkataDateTime(value);
  }

  download(certificate: CertificateDto): void {
    if (certificate.status === 'REVOKED' || this.downloadingId() !== null) {
      return;
    }

    this.downloadingId.set(certificate.id);
    this.errorMessage.set(null);

    this.certificatesApi.download(certificate.id).subscribe({
      next: (response) => {
        const blob = response.body;
        if (!blob) {
          this.downloadingId.set(null);
          this.errorMessage.set('The server did not return a PDF.');
          return;
        }

        const filename =
          this.filenameFromHeader(response.headers.get('Content-Disposition')) ??
          `certificate-${certificate.certificateCode}.pdf`;

        this.triggerDownload(blob, filename);
        this.downloadingId.set(null);
        this.snackBar.open('Certificate download started.', 'Dismiss', {
          duration: 3500,
        });
      },
      error: (error: unknown) => {
        this.downloadingId.set(null);
        this.errorMessage.set(formatApiError(error, 'Could not download the certificate.'));
      },
    });
  }

  retry(): void {
    this.load();
  }

  private load(): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.certificatesApi.myCertificates(this.pageIndex(), this.pageSize).subscribe({
      next: (response) => {
        this.pageData.set(response);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.errorMessage.set(formatApiError(error, 'Could not load your certificates.'));
      },
    });
  }

  private triggerDownload(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    anchor.style.display = 'none';
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  private filenameFromHeader(header: string | null): string | null {
    if (!header) {
      return null;
    }

    const match = header.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i);
    if (!match?.[1]) {
      return null;
    }

    try {
      return decodeURIComponent(match[1]);
    } catch {
      return match[1];
    }
  }
}
