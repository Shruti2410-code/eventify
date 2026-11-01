import { Injectable } from '@angular/core';

const TOKEN_KEY = 'eventify.accessToken';

@Injectable({ providedIn: 'root' })
export class TokenStorageService {
  get(): string | null {
    try {
      return localStorage.getItem(TOKEN_KEY);
    } catch {
      return null;
    }
  }

  set(token: string): void {
    try {
      localStorage.setItem(TOKEN_KEY, token);
    } catch {
      // Storage can be unavailable (private mode, blocked storage); the
      // in-memory session still works for the current tab.
    }
  }

  clear(): void {
    try {
      localStorage.removeItem(TOKEN_KEY);
    } catch {
      // Ignore storage failures.
    }
  }
}
