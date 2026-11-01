import { Component, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

/** Routes the signed-in user to their role's home page. */
@Component({
  selector: 'app-redirect',
  template: '',
})
export class RedirectComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  ngOnInit(): void {
    void this.router.navigateByUrl(this.auth.homeRoute(), { replaceUrl: true });
  }
}
