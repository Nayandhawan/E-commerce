import { HTTP_INTERCEPTORS, HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AuthInterceptor } from './services/interceptors/auth.interceptor';
import { NotificationService } from './services/notification/notification.service';
import { roleGuard } from './services/auth/role.guard';
import { errorMessage } from './services/error-message';
import { UserStorageService } from './services/storage/user-storage.service';
import { environment } from '../environments/environment';

describe('Session', () => {
  let router: jasmine.SpyObj<Router>;
  let http: HttpTestingController;

  const logIn = (role: string) => {
    localStorage.setItem('ecom-token', 'token');
    localStorage.setItem('ecom-user', JSON.stringify({ userId: 7, role }));
  };

  beforeEach(() => {
    localStorage.clear();
    router = jasmine.createSpyObj('Router', ['navigate', 'createUrlTree'], { url: '/customer/my_orders' });
    router.createUrlTree.and.returnValue('login page' as any);
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: router },
        { provide: HTTP_INTERCEPTORS, useClass: AuthInterceptor, multi: true },
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => localStorage.clear());

  const open = (role: 'ADMIN' | 'CUSTOMER') =>
    TestBed.runInInjectionContext(() => roleGuard(role)(null as any, { url: '/customer/my_orders' } as any)) as any;

  it('sends visitors and the wrong role to the login page', () => {
    expect(open('CUSTOMER')).toBe('login page');
    expect(router.createUrlTree).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/customer/my_orders' } });
    logIn('CUSTOMER');
    expect(open('CUSTOMER')).toBeTrue();
    expect(open('ADMIN')).toBe('login page');
  });

  it('signs out when the server says the session has ended', () => {
    logIn('CUSTOMER');
    TestBed.inject(HttpClient).get('/api/customer/products').subscribe({ error: () => {} });
    const request = http.expectOne('/api/customer/products');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token');
    request.flush('', { status: 401, statusText: 'Unauthorized' });
    expect(UserStorageService.getToken()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/customer/my_orders' } });
  });

  it('stays signed in when an action is only forbidden', () => {
    logIn('CUSTOMER');
    TestBed.inject(HttpClient).get('/api/admin/orders').subscribe({ error: () => {} });
    http.expectOne('/api/admin/orders').flush('', { status: 403, statusText: 'Forbidden' });
    expect(UserStorageService.getToken()).toBe('token');
  });

  it('forgets a session that has run out, so the shop opens instead of the login page', () => {
    const tokenEnding = (when: number) => `x.${btoa(JSON.stringify({ exp: when }))}.x`;
    logIn('CUSTOMER');
    localStorage.setItem('ecom-token', tokenEnding(Date.now() / 1000 + 60));
    UserStorageService.dropExpiredSession();
    expect(UserStorageService.isCustomerLoggedIn()).toBeTrue();
    localStorage.setItem('ecom-token', tokenEnding(Date.now() / 1000 - 60));
    UserStorageService.dropExpiredSession();
    expect(UserStorageService.isCustomerLoggedIn()).toBeFalse();
  });

  it('loads notifications from the configured server', () => {
    logIn('CUSTOMER');
    TestBed.inject(NotificationService).getNotifications().subscribe();
    http.expectOne(environment.apiUrl + 'api/customer/notifications/7').flush([]);
  });

  it('shows the message the server sent', () => {
    expect(errorMessage({ error: { message: 'Only 2 in stock' } }, 'x')).toBe('Only 2 in stock');
    expect(errorMessage({ error: 'Order not found' }, 'x')).toBe('Order not found');
    expect(errorMessage({ error: '<html>' }, 'Try again')).toBe('Try again');
    expect(errorMessage(undefined, 'Try again')).toBe('Try again');
  });
});
