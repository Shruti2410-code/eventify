import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, computed, inject } from '@angular/core';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthResponse, LoginRequest, RegisterRequest, Role, UserDto } from '../models/api.models';
import { SILENT_ERROR } from '../http/silent-error.token';
import { SessionStore } from './session.store';
import { TokenStorageService } from './token-storage.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly tokenStorage = inject(TokenStorageService);
  private readonly session = inject(SessionStore);
  private readonly apiUrl = `${environment.apiBaseUrl}/auth`;

  readonly currentUser = this.session.user;
  readonly isLoggedIn = computed(() => this.currentUser() !== null);
  readonly homeRoute = computed(() => {
    switch (this.currentUser()?.role) {
      case 'STUDENT':
        return '/events';
      case 'CLUB_ADMIN':
      case 'SUPER_ADMIN':
        return '/admin';
      default:
        return '/login';
    }
  });

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.apiUrl}/login`, request)
      .pipe(tap((response) => this.applySession(response)));
  }

  register(request: RegisterRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.apiUrl}/register`, request)
      .pipe(tap((response) => this.applySession(response)));
  }

  /** Fetches the current user and updates the session. */
  me(options: { silent?: boolean } = {}): Observable<UserDto> {
    const context = new HttpContext();
    if (options.silent) {
      context.set(SILENT_ERROR, true);
    }

    return this.http
      .get<UserDto>(`${this.apiUrl}/me`, { context })
      .pipe(tap((user) => this.session.setUser(user)));
  }

  /**
   * Restores the session on startup by calling GET /api/auth/me when a token
   * exists. Failures clear the local session without blocking app startup.
   */
  restoreSession(): Observable<void> {
    if (!this.tokenStorage.get()) {
      this.session.clear();
      return of(undefined);
    }

    return this.me({ silent: true }).pipe(
      map(() => undefined),
      catchError(() => {
        this.clearSession();
        return of(undefined);
      }),
    );
  }

  hasRole(roles: Role[]): boolean {
    const user = this.currentUser();
    return user !== null && roles.includes(user.role);
  }

  logout(): void {
    this.clearSession();
  }

  clearSession(): void {
    this.tokenStorage.clear();
    this.session.clear();
  }

  private applySession(response: AuthResponse): void {
    this.tokenStorage.set(response.accessToken);
    this.session.setUser(response.user);
  }
}
