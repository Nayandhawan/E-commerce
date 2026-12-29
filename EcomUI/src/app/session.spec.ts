import { HTTP_INTERCEPTORS, HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AuthInterceptor } from './services/interceptors/auth.interceptor';
import { NotificationService } from './services/notification/notification.service';
import { SessionService } from './services/auth/session.service';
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

  it('renews the token once for requests that fail together, then repeats them', () => {
    logIn('CUSTOMER');
    const answers: any[] = [];
    for (const url of ['/api/a', '/api/b']) TestBed.inject(HttpClient).get(url).subscribe(a => answers.push(a));
    const requests = ['/api/a', '/api/b'].map(url => http.expectOne(url));
    expect(requests[0].request.headers.get('Authorization')).toBe('Bearer token');
    requests.forEach(r => r.flush('', { status: 401, statusText: 'Unauthorized' }));
    const refresh = http.expectOne(environment.apiUrl + 'api/auth/refresh');
    expect(refresh.request.withCredentials).toBeTrue();
    refresh.flush({ userId: 7, role: 'CUSTOMER', token: 'new' });
    for (const url of ['/api/a', '/api/b']) {
      const again = http.expectOne(url);
      expect(again.request.headers.get('Authorization')).toBe('Bearer new');
      again.flush(url);
    }
    expect(answers).toEqual(['/api/a', '/api/b']);
    expect(UserStorageService.getToken()).toBe('new');
  });

  it('asks for a new sign-in when the session has ended, and remembers the page', () => {
    logIn('CUSTOMER');
    TestBed.inject(HttpClient).get('/api/a').subscribe({ error: () => {} });
    http.expectOne('/api/a').flush('', { status: 401, statusText: 'Unauthorized' });
    http.expectOne(environment.apiUrl + 'api/auth/refresh').flush('', { status: 401, statusText: 'Unauthorized' });
    expect(UserStorageService.getToken()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/customer/my_orders' } });
  });

  it('shows the shop as a visitor when the session ended there', () => {
    logIn('CUSTOMER');
    (Object.getOwnPropertyDescriptor(router, 'url')!.get as jasmine.Spy).and.returnValue('/customer/dashboard');
    const reload = spyOn(TestBed.inject(SessionService), 'reload');
    TestBed.inject(SessionService).refresh().subscribe({ error: () => {} });
    http.expectOne(environment.apiUrl + 'api/auth/refresh').flush('', { status: 401, statusText: 'Unauthorized' });
    expect(reload).toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('stays signed in when the server cannot be reached', () => {
    logIn('CUSTOMER');
    TestBed.inject(SessionService).refresh().subscribe({ error: () => {} });
    http.expectOne(environment.apiUrl + 'api/auth/refresh').error(new ProgressEvent('offline'));
    expect(UserStorageService.getToken()).toBe('token');
  });

  it('stays signed in when an action is only forbidden', () => {
    logIn('CUSTOMER');
    TestBed.inject(HttpClient).get('/api/admin/orders').subscribe({ error: () => {} });
    http.expectOne('/api/admin/orders').flush('', { status: 403, statusText: 'Forbidden' });
    expect(UserStorageService.getToken()).toBe('token');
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
