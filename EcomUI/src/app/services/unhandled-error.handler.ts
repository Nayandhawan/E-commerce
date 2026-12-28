import { HttpErrorResponse } from '@angular/common/http';
import { ErrorHandler, Injectable, Injector, NgZone } from '@angular/core';
import { MessageService } from 'primeng/api';
import { errorMessage } from './error-message';

/** Shows a message for any failed request that a page did not handle itself. */
@Injectable()
export class UnhandledErrorHandler extends ErrorHandler {
  constructor(private injector: Injector) { super(); }

  override handleError(error: any): void {
    const cause = error?.rejection ?? error;
    // A 401 already sends the user to the login page
    if (cause instanceof HttpErrorResponse && cause.status !== 401) {
      const detail = cause.status === 0 ? 'Could not reach the shop. Check your connection.' : errorMessage(cause, 'Something went wrong. Please try again.');
      this.injector.get(NgZone).run(() =>
        this.injector.get(MessageService).add({ severity: 'error', summary: 'Error', detail, life: 5000 }));
    }
    super.handleError(error);
  }
}
