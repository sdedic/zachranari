import assert from 'node:assert/strict';
import { after, afterEach, before, beforeEach, mock, test } from 'node:test';
import { apiFetch } from '../src/api/http.ts';

const originalWindow = globalThis.window;
const originalDocument = globalThis.document;
before(() => {
  globalThis.window = { location: { origin: 'https://firefighters.test' } };
  globalThis.document = { cookie: '' };
});
after(() => {
  if (originalWindow === undefined) delete globalThis.window;
  else globalThis.window = originalWindow;
  if (originalDocument === undefined) delete globalThis.document;
  else globalThis.document = originalDocument;
});
beforeEach(() => { document.cookie = 'XSRF-TOKEN=initial-token'; });
afterEach(() => mock.restoreAll());

function mockServer(status = 204) {
  return mock.method(globalThis, 'fetch', async () => new Response(null, { status }));
}

for (const method of ['POST', 'PUT', 'PATCH', 'DELETE']) {
  test(`${method} copies the cookie into the CSRF header without an extra request`, async () => {
    const fetch = mockServer();
    const controller = new AbortController();
    const body = JSON.stringify({ status: 'READY' });
    const response = await apiFetch('/api/games/42', {
      method: method.toLowerCase(),
      headers: { 'Content-Type': 'application/json', 'X-Request-ID': 'request-42' },
      body,
      signal: controller.signal,
    });

    assert.equal(response.status, 204);
    assert.equal(fetch.mock.callCount(), 1);
    const [path, options] = fetch.mock.calls[0].arguments;
    assert.equal(String(path), 'https://firefighters.test/api/games/42');
    assert.equal(options.headers.get('X-XSRF-TOKEN'), 'initial-token');
    assert.equal(options.headers.get('Content-Type'), 'application/json');
    assert.equal(options.headers.get('X-Request-ID'), 'request-42');
    assert.equal(options.method, method);
    assert.equal(options.body, body);
    assert.equal(options.signal, controller.signal);
    assert.equal(options.credentials, 'same-origin');
    assert.equal(options.mode, 'same-origin');
  });
}

test('safe methods work without a CSRF cookie or extra requests', async () => {
  document.cookie = '';
  const fetch = mockServer();
  await apiFetch('/auth/me');
  await apiFetch('/public/games/preview', { method: 'HEAD' });
  await apiFetch('/public/games/preview', { method: 'OPTIONS' });
  assert.equal(fetch.mock.callCount(), 3);
  for (const call of fetch.mock.calls) {
    assert.equal(call.arguments[1].headers.has('X-XSRF-TOKEN'), false);
  }
});

test('uses the newly issued cookie after login and logout without caching old tokens', async () => {
  const fetch = mock.method(globalThis, 'fetch', async path => {
    if (new URL(path).pathname === '/auth/login') document.cookie = 'XSRF-TOKEN=after-login';
    if (new URL(path).pathname === '/auth/logout') document.cookie = 'XSRF-TOKEN=after-logout';
    return new Response(null, { status: 204 });
  });
  await apiFetch('/auth/login', { method: 'POST' });
  await apiFetch('/auth/logout', { method: 'POST' });
  await apiFetch('/auth/login', { method: 'POST' });
  assert.equal(fetch.mock.callCount(), 3);
  assert.deepEqual(fetch.mock.calls.map(call => call.arguments[1].headers.get('X-XSRF-TOKEN')),
    ['initial-token', 'after-login', 'after-logout']);
});

test('reads and decodes the exact CSRF cookie amongst other cookies', async () => {
  document.cookie = 'JSESSIONID=private; NOT-XSRF-TOKEN=wrong; XSRF-TOKEN=token%2Bvalue%3D; other=ignored';
  const fetch = mockServer();
  await apiFetch('/api/games/42', { method: 'PUT', headers: new Headers({ 'X-XSRF-TOKEN': 'stale' }) });
  assert.equal(fetch.mock.calls[0].arguments[1].headers.get('X-XSRF-TOKEN'), 'token+value=');
});

test('concurrent mutations each send once without token lookups or coordination', async () => {
  const fetch = mockServer();
  await Promise.all([
    apiFetch('/api/games/42', { method: 'POST' }),
    apiFetch('/api/games/43', { method: 'DELETE' }),
  ]);
  assert.equal(fetch.mock.callCount(), 2);
  for (const call of fetch.mock.calls) {
    assert.equal(call.arguments[1].headers.get('X-XSRF-TOKEN'), 'initial-token');
  }
});

test('missing or empty CSRF cookies prevent mutations without sending a request', async () => {
  const fetch = mockServer();
  for (const cookie of ['', 'JSESSIONID=private', 'XSRF-TOKEN=', 'NOT-XSRF-TOKEN=wrong']) {
    document.cookie = cookie;
    await assert.rejects(apiFetch('/api/games/42', { method: 'DELETE' }), /Reload the page/);
  }
  assert.equal(fetch.mock.callCount(), 0);
});

test('a malformed encoded cookie prevents sending the mutation', async () => {
  document.cookie = 'XSRF-TOKEN=%broken';
  const fetch = mockServer();
  await assert.rejects(apiFetch('/api/games/42', { method: 'POST' }), URIError);
  assert.equal(fetch.mock.callCount(), 0);
});

test('rejects external URLs and paths outside the API before sending anything', async () => {
  const fetch = mockServer();
  for (const path of ['https://other.test/api/games', '//other.test/api/games', '/assets/image.svg', '/api/../outside', '/auth-other/login', '/signup-other', '/public-other/info', '/signup/../outside', '/auth/../outside', '/users-other/player', '/users/../outside', '/games-other/42', '/games/../outside', '/signup']) {
    await assert.rejects(apiFetch(path, { method: 'POST' }), /must target this application/);
  }
  assert.equal(fetch.mock.callCount(), 0);
});

for (const status of [401, 403]) {
  test(`${status} responses are returned without replaying the mutation`, async () => {
    const fetch = mockServer(status);
    const response = await apiFetch('/api/games/42', { method: 'DELETE' });
    assert.equal(response.status, status);
    assert.equal(fetch.mock.callCount(), 1);
  });
}

test('already-cancelled mutations are not sent', async () => {
  const fetch = mockServer();
  await assert.rejects(apiFetch('/api/games/42', {
    method: 'DELETE', signal: AbortSignal.abort(),
  }), { name: 'AbortError' });
  assert.equal(fetch.mock.callCount(), 0);
});

for (const path of ['/games', '/auth/signup', '/auth/me/verify', '/auth/login', '/users/player/confirmations', '/users/player/email-change']) {
  test(`${path} mutations use the shared CSRF protection`, async () => {
    const fetch = mockServer();
    await apiFetch(path, { method: 'POST' });
    assert.equal(fetch.mock.callCount(), 1);
    const [url, options] = fetch.mock.calls[0].arguments;
    assert.equal(new URL(url).pathname, path);
    assert.equal(options.headers.get('X-XSRF-TOKEN'), 'initial-token');
    assert.equal(options.credentials, 'same-origin');
  });
}
