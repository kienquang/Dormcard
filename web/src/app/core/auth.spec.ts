import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';

import { authInterceptor } from './auth.interceptor';
import { AuthService, REFRESH_TOKEN_KEY } from './auth.service';
import { roleGuard } from './guards';
import { Role, TokenPair, User } from './models';

function user(role: Role, mustChangePassword = false): User {
  return { id: 1, username: 'u', role, studentId: null, mustChangePassword, disabled: false };
}

function pair(access: string, refresh: string, role: Role = 'ADMIN'): TokenPair {
  return { accessToken: access, refreshToken: refresh, expiresIn: 900, user: user(role) };
}

const UNAUTHORIZED = { status: 401, statusText: 'Unauthorized' };

describe('authentication', () => {
  let auth: AuthService;
  let http: HttpClient;
  let server: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpClient);
    server = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  });

  afterEach(() => server.verify());

  async function signIn(): Promise<void> {
    const done = auth.login('u', 'p');
    server.expectOne('/api/auth/login').flush(pair('a1', 'r1'));
    await done;
  }

  it('should_keep_the_refresh_token_but_not_the_access_token_in_storage', async () => {
    await signIn();

    expect(auth.accessToken()).toBe('a1');
    expect(sessionStorage.getItem(REFRESH_TOKEN_KEY)).toBe('r1');
    expect(JSON.stringify(sessionStorage)).not.toContain('a1');
  });

  it('should_send_the_access_token_as_bearer', async () => {
    await signIn();

    http.get('/api/x').subscribe();

    const request = server.expectOne('/api/x');
    expect(request.request.headers.get('Authorization')).toBe('Bearer a1');
    request.flush({});
  });

  it('should_refresh_once_and_retry_when_two_requests_get_401', async () => {
    await signIn();
    const results: unknown[] = [];
    http.get('/api/x').subscribe((body) => results.push(body));
    http.get('/api/y').subscribe((body) => results.push(body));

    server.expectOne('/api/x').flush({ code: 'UNAUTHENTICATED' }, UNAUTHORIZED);
    server.expectOne('/api/y').flush({ code: 'UNAUTHENTICATED' }, UNAUTHORIZED);
    server.expectOne('/api/auth/refresh').flush(pair('a2', 'r2'));
    await new Promise((resolve) => setTimeout(resolve));
    server.expectOne('/api/x').flush({ n: 1 });
    server.expectOne('/api/y').flush({ n: 2 });

    expect(results.length).toBe(2);
    expect(sessionStorage.getItem(REFRESH_TOKEN_KEY)).toBe('r2');
  });

  it('should_go_to_login_when_refresh_fails', async () => {
    await signIn();
    http.get('/api/x').subscribe({ error: () => undefined });

    server.expectOne('/api/x').flush({}, UNAUTHORIZED);
    server.expectOne('/api/auth/refresh').flush({ code: 'INVALID_REFRESH_TOKEN' }, UNAUTHORIZED);
    await new Promise((resolve) => setTimeout(resolve));

    expect(auth.user()).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });

  it('should_restore_the_session_from_the_stored_refresh_token', async () => {
    sessionStorage.setItem(REFRESH_TOKEN_KEY, 'r9');

    const done = auth.restore();
    server.expectOne('/api/auth/refresh').flush(pair('a9', 'r10'));
    await done;

    expect(auth.user()?.username).toBe('u');
  });

  it('should_not_call_the_server_when_there_is_nothing_to_restore', async () => {
    await auth.restore();

    expect(auth.user()).toBeNull();
  });

  function guard(...roles: Role[]): boolean | string {
    const result = TestBed.runInInjectionContext(() =>
      roleGuard(...roles)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
    return result instanceof UrlTree ? router.serializeUrl(result) : (result as boolean);
  }

  it('should_allow_a_matching_role', () => {
    auth.user.set(user('CASHIER'));

    expect(guard('MANAGER', 'CASHIER')).toBeTrue();
  });

  it('should_send_another_role_to_its_own_home', () => {
    auth.user.set(user('MANAGER'));

    expect(guard('ADMIN')).toBe('/admin/dashboard');
  });

  it('should_force_password_change_before_entering', () => {
    auth.user.set(user('ADMIN', true));

    expect(guard('ADMIN')).toBe('/change-password');
  });

  it('should_send_anonymous_users_to_login', () => {
    expect(guard('ADMIN')).toBe('/login');
  });
});
