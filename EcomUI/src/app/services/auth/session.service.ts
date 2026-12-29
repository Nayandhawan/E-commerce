import { HttpBackend, HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, throwError } from 'rxjs';
import { catchError, finalize, map, shareReplay, tap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { UserStorageService } from '../storage/user-storage.service';

const AUTH = environment.apiUrl + 'api/auth/';
const OPTIONS = { withCredentials: true };
/** Pages a visitor can use without an account. The cart is left out, because this one belongs to an account. */
const OPEN_TO_VISITORS = /^\/(customer\/(dashboard|product|compare)|login|signup)/;

/** Renews the short access token with the refresh cookie, which only the server can read. */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private refreshing$: Observable<string> | null = null;
  private http: HttpClient;

  // HttpBackend skips the interceptor, which itself needs this service
  constructor(backend: HttpBackend, private storage: UserStorageService, private router: Router) {
    this.http = new HttpClient(backend);
  }

  /** Requests that fail together share one refresh. */
  refresh(): Observable<string> {
    this.refreshing$ ??= this.http.post<any>(AUTH + 'refresh', {}, OPTIONS).pipe(
      tap(user => {
        this.storage.saveToken(user.token);
        this.storage.saveUser(user);
      }),
      map(user => user.token as string),
      catchError(err => {
        // Only a clear "no" ends the session. Being offline doesn't.
        if (err.status === 401) this.ended();
        return throwError(() => err);
      }),
      finalize(() => this.refreshing$ = null),
      shareReplay(1)
    );
    return this.refreshing$;
  }

  logout(everywhere = false): Observable<any> {
    if (!everywhere) return this.http.post(AUTH + 'logout', {}, OPTIONS);
    return this.http.post(AUTH + 'logout-all', {}, { ...OPTIONS, headers: { Authorization: 'Bearer ' + UserStorageService.getToken() } });
  }

  private ended(): void {
    if (!UserStorageService.getToken()) return;
    UserStorageService.signOut();
    if (OPEN_TO_VISITORS.test(this.router.url)) this.reload();
    else this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
  }

  /** Shows the same page again as a visitor. */
  reload(): void {
    window.location.reload();
  }
}
