import { Injectable } from '@angular/core';
import { Router } from '@angular/router';
import { MessageService } from 'primeng/api';
import { UserStorageService } from '../storage/user-storage.service';

/** For actions that need an account. After signing in, the visitor comes back to the same page. */
@Injectable({ providedIn: 'root' })
export class SignInService {
  constructor(private router: Router, private messages: MessageService) {}

  /** True when signed in. Otherwise explains why and opens the sign-in page. */
  required(reason: string): boolean {
    if (UserStorageService.isCustomerLoggedIn()) return true;
    this.messages.add({ severity: 'info', summary: 'Sign in needed', detail: reason, life: 4000 });
    this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
    return false;
  }
}
