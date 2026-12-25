import assert from 'node:assert/strict';
import { test } from 'node:test';
import { returnDestination, routeAccess, routeRedirect } from '../src/routing/routing.ts';

test('only the index and auth subtree are unprotected, with state-specific auth pages', () => {
  for (const path of ['/', '/?from=games#preview']) {
    assert.equal(routeAccess(path), 'public', path);
  }
  for (const path of ['/auth/login', '/auth/signup', '/auth/login/', '/%61uth/login',
    '/auth', '/auth/', '/auth/unknown', '/AUTH/unknown']) {
    assert.equal(routeAccess(path), 'anonymous', path);
  }
  for (const path of ['/auth/confirm', '/auth/confirm/', '/AUTH/confirm', '/auth/%63onfirm']) {
    assert.equal(routeAccess(path), 'pending', path);
  }
  for (const path of ['/profile', '/games/123', '/unknown-page', '/auth-other/login', '/login', '/signup', '/confirm']) {
    assert.equal(routeAccess(path), 'confirmed', path);
  }
});

test('unknown auth pages follow the default anonymous-page redirects', () => {
  const access = routeAccess('/auth/unknown');
  assert.equal(routeRedirect(access, 'ANONYMOUS', '/games/123'), null);
  assert.equal(routeRedirect(access, 'REGISTRATION_PENDING', '/games/123'), '/auth/confirm');
  assert.equal(routeRedirect(access, 'AUTHENTICATED', '/games/123'), '/games/123');
  assert.equal(routeRedirect(access, 'AUTHENTICATED', undefined), '/');
});

test('public pages allow all account states', () => {
  for (const state of ['ANONYMOUS', 'REGISTRATION_PENDING', 'AUTHENTICATED']) {
    assert.equal(routeRedirect('public', state, '/profile'), null);
  }
});

test('anonymous sessions can open login/signup but must sign in for confirmation and profile', () => {
  assert.equal(routeRedirect('anonymous', 'ANONYMOUS', '/'), null);
  assert.equal(routeRedirect('pending', 'ANONYMOUS', '/'), '/auth/login');
  for (const path of ['/profile', '/games/123', '/unknown-page', '/login']) {
    assert.equal(routeRedirect(routeAccess(path), 'ANONYMOUS', path), '/auth/login');
  }
});

test('pending sessions are directed to confirmation without opening the profile', () => {
  assert.equal(routeRedirect('anonymous', 'REGISTRATION_PENDING', '/profile'), '/auth/confirm');
  assert.equal(routeRedirect('pending', 'REGISTRATION_PENDING', '/profile'), null);
  assert.equal(routeRedirect('confirmed', 'REGISTRATION_PENDING', '/profile'), '/auth/confirm');
});

test('confirmed sessions can open profiles and leave login/signup/confirmation for the return destination', () => {
  assert.equal(routeRedirect('confirmed', 'AUTHENTICATED', '/profile'), null);
  assert.equal(routeRedirect('anonymous', 'AUTHENTICATED', '/profile'), '/profile');
  assert.equal(routeRedirect('pending', 'AUTHENTICATED', '/profile'), '/profile');
  assert.equal(routeRedirect('anonymous', 'AUTHENTICATED', undefined), '/');
});

test('protected destinations include future and unknown routes and preserve queries and fragments', () => {
  for (const destination of [
    '/profile',
    '/profile?tab=account',
    '/profile#settings',
    '/profile?tab=account#settings',
    '/profile?next=https://example.test',
    '/games/123?tab=players#team', '/unknown-page', '/profile/unknown',
    '/auth-other/login', '/login', '/signup', '/confirm',
  ]) {
    assert.equal(returnDestination(destination), destination);
    assert.equal(routeRedirect('anonymous', 'AUTHENTICATED', destination), destination);
    assert.equal(routeRedirect('pending', 'AUTHENTICATED', destination), destination);
    assert.equal(routeRedirect('confirmed', 'AUTHENTICATED', destination), null);
  }
});

test('return destinations reject external, malformed, and unprotected URLs', () => {
  for (const destination of [
    'https://example.test', '//example.test', '///example.test',
    'profile', '', '/\\example.test', '/profile\\',
    '/profile\n', '/profile?tab=\taccount', '/profile\u0000', '/profile\u007f',
    '/', '/?from=login', '/#games', '/auth', '/auth/', '/auth/login', '/auth/signup',
    '/auth/confirm', '/auth/unknown', '/auth/login?returnTo=/profile',
    '/AUTH/login', '/%61uth/login', '/auth/%6cogin',
    '/games/../auth/login', '/games/%2e%2e/auth/login', '/games/..//example.test',
    undefined, null, {}, 123,
  ]) {
    assert.equal(returnDestination(destination), '/', String(destination));
    assert.equal(routeRedirect('anonymous', 'AUTHENTICATED', destination), '/');
    assert.equal(routeRedirect('pending', 'AUTHENTICATED', destination), '/');
  }
});

test('normalization happens before access classification and preserves the normalized destination', () => {
  assert.equal(routeAccess('/games/../auth/login'), 'anonymous');
  assert.equal(routeAccess('/auth/../profile'), 'confirmed');
  assert.equal(returnDestination('/auth/../games/123?tab=players#team'), '/games/123?tab=players#team');
  assert.equal(returnDestination('/games/%2e%2e/profile'), '/profile');
});
