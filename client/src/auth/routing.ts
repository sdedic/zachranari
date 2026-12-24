import { matchRoutes } from 'react-router';
import { pendingRouteDefinitions, unprotectedRoutes } from '../routing/routeDefinitions.ts';
import type { LoginState } from './api';

export type RouteAccess = 'public' | 'anonymous' | 'pending' | 'confirmed';

/** Normalize before classifying so dot segments cannot redirect back to an auth page. */
function internalDestination(value: unknown): string | null {
  if (
    typeof value !== 'string' ||
    !value.startsWith('/') ||
    value.startsWith('//') ||
    /[\\\u0000-\u001f\u007f]/.test(value)
  ) {
    return null;
  }

  const url = new URL(value, 'https://router.invalid');
  if (url.origin !== 'https://router.invalid' || url.pathname.startsWith('//')) return null;
  return url.pathname + url.search + url.hash;
}

function isUnprotected(path: string): boolean {
  return matchRoutes(unprotectedRoutes, path) !== null;
}

export function routeAccess(pathname: string): RouteAccess {
  const path = internalDestination(pathname);
  if (!path) return 'confirmed';
  const matches = matchRoutes(unprotectedRoutes, path);
  if (!matches) return 'confirmed';
  if (matchRoutes(Object.values(pendingRouteDefinitions), path)) return 'pending';
  return matches.at(-1)?.route.path === '/' ? 'public' : 'anonymous';
}

/** Unknown internal pages are protected too; they can show Not Found after sign-in. */
export function returnDestination(value: unknown): string {
  const path = internalDestination(value);
  return path && !isUnprotected(path) ? path : '/';
}

export function routeRedirect(access: RouteAccess, state: LoginState['state'], returnTo: unknown): string | null {
  if (access === 'public') return null;
  if (state === 'ANONYMOUS') return access === 'anonymous' ? null : '/auth/login';
  if (state === 'REGISTRATION_PENDING') return access === 'pending' ? null : '/auth/confirm';
  return access === 'confirmed' ? null : returnDestination(returnTo);
}
