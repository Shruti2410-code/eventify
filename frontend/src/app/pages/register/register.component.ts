import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { formatApiError, getApiError } from '../../core/http/api-error.util';
import { ApiFieldError, RegisterRequest } from '../../core/models/api.models';

@Component({
  selector: 'app-register',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    RouterLink,
  ],
  templateUrl: './register.component.html',
  styleUrl: './register.component.scss',
})
export class RegisterComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  readonly loading = signal(false);
  readonly submitted = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly fieldErrors = signal<ApiFieldError[]>([]);
  readonly years = [1, 2, 3, 4, 5];

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    password: [
      '',
      [
        Validators.required,
        Validators.minLength(8),
        Validators.maxLength(72),
        Validators.pattern(/^(?=.*[A-Za-z])(?=.*\d).+$/),
      ],
    ],
    rollNumber: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(30)]],
    department: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(80)]],
    yearOfStudy: this.fb.control<number | null>(null, [
      Validators.required,
      Validators.min(1),
      Validators.max(5),
    ]),
  });

  showError(
    name: 'name' | 'email' | 'password' | 'rollNumber' | 'department' | 'yearOfStudy',
  ): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.touched || this.submitted());
  }

  submit(): void {
    if (this.loading()) {
      return;
    }

    this.submitted.set(true);
    this.errorMessage.set(null);
    this.fieldErrors.set([]);

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const value = this.form.getRawValue();
    if (value.yearOfStudy == null) {
      return;
    }

    const request: RegisterRequest = {
      name: value.name.trim(),
      email: value.email.trim(),
      password: value.password,
      rollNumber: value.rollNumber.trim(),
      department: value.department.trim(),
      yearOfStudy: value.yearOfStudy,
    };

    this.loading.set(true);
    this.auth.register(request).subscribe({
      next: () => {
        void this.router.navigateByUrl(this.auth.homeRoute());
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.errorMessage.set(formatApiError(error));
        this.fieldErrors.set(getApiError(error)?.fieldErrors ?? []);
      },
    });
  }
}
