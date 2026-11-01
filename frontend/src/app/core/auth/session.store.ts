import { Injectable, signal } from '@angular/core';
import { UserDto } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly userState = signal<UserDto | null>(null);

  readonly user = this.userState.asReadonly();

  setUser(user: UserDto | null): void {
    this.userState.set(user);
  }

  clear(): void {
    this.userState.set(null);
  }
}
