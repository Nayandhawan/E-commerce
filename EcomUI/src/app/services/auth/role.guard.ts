import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { UserStorageService } from '../storage/user-storage.service';

/** Keeps people out of pages they cannot use. The server makes the real access decision. */
export const roleGuard = (role: 'ADMIN' | 'CUSTOMER'): CanActivateFn => (_route, state) =>
  (!!UserStorageService.getToken() && UserStorageService.getUserRole() === role)
    || inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });

/** The shop is open to visitors and customers. Admins go to their own dashboard. */
export const shopGuard: CanActivateFn = () =>
  !UserStorageService.isAdminLoggedIn() || inject(Router).createUrlTree(['/admin/dashboard']);
