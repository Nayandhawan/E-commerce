import { errorMessage } from '../../services/error-message';
import { Injectable, inject } from '@angular/core';
import { Actions, createEffect, ofType } from '@ngrx/effects';
import { Action } from '@ngrx/store';
import { Router } from '@angular/router';
import { catchError, map, switchMap, tap } from 'rxjs/operators';
import { Observable, of } from 'rxjs';
import { AuthService } from '../../services/auth/auth.service';
import { UserStorageService } from '../../services/storage/user-storage.service';
import { login, loginSuccess, loginFailure, logout } from './auth.actions';

@Injectable()
export class AuthEffects {
  private actions$ = inject(Actions);
  private authService = inject(AuthService);
  private router = inject(Router);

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
            this.router.navigateByUrl('customer/dashboard');
          }
        })
      ),
    { dispatch: false }
  );

  logout$ = createEffect(
    () =>
      this.actions$.pipe(
        ofType(logout),
        tap(() => {
          UserStorageService.signOut();
          this.router.navigateByUrl('login');
        })
      ),
    { dispatch: false }
  );
}
