import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { UserStorageService } from '../storage/user-storage.service';

/** Keeps people out of pages they cannot use. The server makes the real access decision. */
export const roleGuard = (role: 'ADMIN' | 'CUSTOMER'): CanActivateFn => () =>
  (!!UserStorageService.getToken() && UserStorageService.getUserRole() === role)
    || inject(Router).createUrlTree(['/login']);
