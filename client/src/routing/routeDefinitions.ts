import type { RouteObject } from 'react-router';

// Exceptions to the default requirement for a fully authenticated account.
export const unprotectedRoutes = [{ path: '/' }, { path: '/auth/*' }] satisfies RouteObject[];

export const pendingRouteDefinitions = {
  confirm: { path: 'auth/confirm' },
} as const satisfies Record<string, RouteObject>;
