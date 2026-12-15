import { HttpErrorResponse, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, from, switchMap, throwError } from 'rxjs';

import { AuthService, LOGIN_URL } from './auth.service';

/** Hai API này không cần token và không được tự làm mới (tránh vòng lặp). */
const PUBLIC_URLS = ['/api/auth/login', '/api/auth/refresh'];

function withToken(request: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
  return token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
}

/** Gắn access token; gặp 401 thì làm mới token một lần rồi gửi lại, không được nữa thì về trang đăng nhập. */
export const authInterceptor: HttpInterceptorFn = (request, next: HttpHandlerFn) => {
  if (!request.url.startsWith('/api/') || PUBLIC_URLS.includes(request.url)) {
    return next(request);
  }
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(withToken(request, auth.accessToken())).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      return from(auth.refresh()).pipe(
        switchMap((refreshed) => {
          if (!refreshed) {
            void router.navigate([LOGIN_URL]);
            return throwError(() => error);
          }
          return next(withToken(request, auth.accessToken()));
        }),
      );
    }),
  );
};
