import { errorMessage } from '../../services/error-message';
import { Injectable, inject } from '@angular/core';
import { Actions, createEffect, ofType } from '@ngrx/effects';
import { Action } from '@ngrx/store';
import { Router } from '@angular/router';
import { catchError, filter, map, switchMap, tap } from 'rxjs/operators';
import { Observable, of } from 'rxjs';
import { SessionService } from '../../services/auth/session.service';
import { AuthService } from '../../services/auth/auth.service';
import { UserStorageService } from '../../services/storage/user-storage.service';
import { loadCart } from '../cart/cart.actions';
import { login, loginSuccess, loginFailure, logout } from './auth.actions';

@Injectable()
export class AuthEffects {
  private actions$ = inject(Actions);
  private authService = inject(AuthService);
  private router = inject(Router);
  private session = inject(SessionService);

  login$ = createEffect(() =>
    this.actions$.pipe(
      ofType(login),
      switchMap(({ username, password }): Observable<Action> =>
        (this.authService.login(username, password) as Observable<boolean>).pipe(
          map(() => {
            const user = UserStorageService.getUser();
            const token = UserStorageService.getToken();
            return loginSuccess({ user, token });
          }),
          catchError(err => of(loginFailure({ error: errorMessage(err, 'Could not log in. Please try again.') })))
        )
      )
    )
  );

  loginSuccess$ = createEffect(
    () =>
      this.actions$.pipe(
        ofType(loginSuccess),
        tap(({ user }) => {
          if (user?.role === 'ADMIN') {
            this.router.navigateByUrl('admin/dashboard');
          } else {
            const returnUrl = this.router.parseUrl(this.router.url).queryParams['returnUrl'];
            this.router.navigateByUrl(/^\/(customer\/|order)/.test(returnUrl ?? '') ? returnUrl : '/customer/dashboard');
          }
        })
      ),
    { dispatch: false }
  );

  /** Also moves the visitor's cart into the account, whichever page opens next. */
  loadCartAfterLogin$ = createEffect(() =>
    this.actions$.pipe(
      ofType(loginSuccess),
      filter(({ user }) => user?.role === 'CUSTOMER'),
      map(() => loadCart())
    )
  );

  logout$ = createEffect(
    () =>
      this.actions$.pipe(
        ofType(logout),
        switchMap(({ everywhere }) => this.session.logout(everywhere).pipe(
          catchError(() => of(null)), // offline: still sign out on this device
          tap(() => {
            UserStorageService.signOut();
            this.router.navigateByUrl('/customer/dashboard');
          })
        ))
      ),
    { dispatch: false }
  );
}
