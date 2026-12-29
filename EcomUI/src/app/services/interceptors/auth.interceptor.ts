import { Injectable } from '@angular/core';
import { HttpInterceptor, HttpRequest, HttpHandler, HttpEvent, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { SessionService } from '../auth/session.service';
import { UserStorageService } from '../storage/user-storage.service';

/** Adds the access token. When it has run out, renews it once and repeats the request. */
@Injectable()
export class AuthInterceptor implements HttpInterceptor {
  constructor(private session: SessionService) {}

  intercept(req: HttpRequest<any>, next: HttpHandler): Observable<HttpEvent<any>> {
    const token = UserStorageService.getToken();
    if (!token || req.url.includes('/auth/')) return next.handle(req);
    return next.handle(this.withToken(req, token)).pipe(
      catchError((err: HttpErrorResponse) => {
        if (err.status !== 401) return throwError(() => err);
        // Another request may have renewed it in the meantime
        const current = UserStorageService.getToken();
        if (current && current !== token) return next.handle(this.withToken(req, current));
        return this.session.refresh().pipe(switchMap(renewed => next.handle(this.withToken(req, renewed))));
      })
    );
  }

  private withToken(req: HttpRequest<any>, token: string): HttpRequest<any> {
    return req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  }
}
