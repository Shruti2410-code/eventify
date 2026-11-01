import { Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BarcodeFormat } from '@zxing/library';
import { ZXingScannerModule } from '@zxing/ngx-scanner';
import { formatApiError, getApiError } from '../../core/http/api-error.util';
import { AttendanceDto } from '../../core/models/api.models';
import { AttendanceService } from '../../core/services/attendance.service';
import { formatKolkataDateTime } from '../../core/util/date.util';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-attendance-scan',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    ZXingScannerModule,
  ],
  templateUrl: './attendance-scan.component.html',
  styleUrl: './attendance-scan.component.scss',
})
export class AttendanceScanComponent {
  private readonly attendanceApi = inject(AttendanceService);
  private readonly snackBar = inject(MatSnackBar);

  readonly isProduction = environment.production;
  readonly secureContext = typeof window !== 'undefined' ? window.isSecureContext : false;
  readonly cameraSupported =
    this.secureContext &&
    typeof navigator !== 'undefined' &&
    !!navigator.mediaDevices?.getUserMedia;

  readonly formats = [BarcodeFormat.QR_CODE];
  readonly scannerEnabled = signal(this.cameraSupported);
  readonly processing = signal(false);
  readonly result = signal<AttendanceDto | null>(null);
  readonly errorCode = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly cameraMessage = signal<string | null>(null);

  readonly devToken = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required],
  });

  onScanSuccess(token: string): void {
    if (this.processing() || this.result() || this.errorCode()) {
      return;
    }

    this.scannerEnabled.set(false);
    this.mark(token);
  }

  onPermissionResponse(hasPermission: boolean): void {
    if (!hasPermission) {
      this.cameraMessage.set(
        'Camera permission was denied. Allow camera access in your browser settings and reload this page.',
      );
    }
  }

  onCamerasNotFound(): void {
    this.cameraMessage.set(
      'No camera was found on this device. You can still mark attendance from a phone with a camera.',
    );
  }

  onScanError(error: Error): void {
    this.cameraMessage.set(
      `The camera scanner reported an error: ${error.message || 'unknown error'}.`,
    );
  }

  submitDevToken(): void {
    if (this.processing()) {
      return;
    }

    this.devToken.markAsTouched();
    if (this.devToken.invalid) {
      return;
    }

    this.mark(this.devToken.value);
  }

  scanAgain(): void {
    this.result.set(null);
    this.errorCode.set(null);
    this.errorMessage.set(null);
    this.cameraMessage.set(null);
    this.scannerEnabled.set(this.cameraSupported);
  }

  formatDateTime(value: string): string {
    return formatKolkataDateTime(value);
  }

  private mark(rawToken: string): void {
    const token = rawToken.trim();
    if (!token) {
      this.errorCode.set('VALIDATION_FAILED');
      this.errorMessage.set('Enter or scan an attendance token.');
      return;
    }

    this.processing.set(true);
    this.result.set(null);
    this.errorCode.set(null);
    this.errorMessage.set(null);
    this.cameraMessage.set(null);

    this.attendanceApi.mark(token).subscribe({
      next: (attendance) => {
        this.processing.set(false);
        this.result.set(attendance);
        this.snackBar.open('Attendance marked successfully.', 'Dismiss', {
          duration: 4000,
        });
      },
      error: (error: unknown) => {
        this.processing.set(false);
        this.scannerEnabled.set(false);
        const apiError = getApiError(error);
        const code = apiError?.code ?? null;
        this.errorCode.set(code);
        this.errorMessage.set(this.errorMessageForCode(code, formatApiError(error)));
      },
    });
  }

  private errorMessageForCode(code: string | null, fallback: string): string {
    switch (code) {
      case 'NOT_REGISTERED':
        return 'You are not registered for this event, so attendance cannot be marked.';
      case 'ATTENDANCE_WINDOW_CLOSED':
        return 'Attendance is not open right now. It opens shortly before the event starts and closes after the event ends.';
      case 'QR_INVALID':
        return 'This QR code is not a valid Eventify attendance token.';
      case 'QR_EXPIRED':
        return 'This QR code has expired. Scan the current QR code shown by the organiser.';
      default:
        return fallback;
    }
  }
}
