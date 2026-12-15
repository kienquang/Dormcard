import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { loadAg } from '../shared/grid/load-ag';
import { AuthService } from './auth.service';
import { Role } from './models';

/** Chỉ điều hướng cho đúng người; quyền thật do máy chủ kiểm tra ở từng API. */
export function roleGuard(...roles: Role[]): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    const user = auth.user();
    if (!user || user.mustChangePassword || !roles.includes(user.role)) {
      return router.parseUrl(auth.homeUrl());
    }
    return true;
  };
}

export const loggedInGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.user() ? true : inject(Router).parseUrl(auth.homeUrl());
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.user() ? inject(Router).parseUrl(auth.homeUrl()) : true;
};

export const homeGuard: CanActivateFn = () => inject(Router).parseUrl(inject(AuthService).homeUrl());

export const agReadyGuard: CanActivateFn = async () => {
  await loadAg();
  return true;
};
