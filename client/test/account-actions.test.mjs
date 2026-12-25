import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createServer } from 'vite';
import { createElement } from 'react';
import { renderToString } from 'react-dom/server';
import config from '../vite.config.ts';

test('provider account actions load canonical identity and preserve partial signup outcomes', async () => {
  const vite = await createServer({ ...config, configFile: false, logLevel: 'silent',
    server: { middlewareMode: true, hmr: false, watch: null } });
  const originalWindow = globalThis.window;
  const originalDocument = globalThis.document;
  const originalFetch = globalThis.fetch;
  globalThis.window = { location: { origin: 'https://firefighters.test' } };
  globalThis.document = { cookie: 'XSRF-TOKEN=test-token' };
  try {
    const { SessionProvider, useSignOut } = await vite.ssrLoadModule('/src/auth');
    const { useAccountActions } = await vite.ssrLoadModule('/src/auth/account/AccountActionsContext.ts');
    const anonymous = { state: 'ANONYMOUS' };
    const pending = { state: 'REGISTRATION_PENDING', username: 'player', userId: 'player' };
    const authenticated = { ...pending, state: 'AUTHENTICATED' };
    const credentials = { username: 'player', password: 'password' };
    let identity = anonymous;
    let failurePath;
    const calls = [];
    globalThis.fetch = async url => {
      const path = new URL(url).pathname;
      calls.push(path);
      if (path === failurePath) return Response.json({ message: 'Rejected' }, { status: 500 });
      if (path === '/auth/me') return Response.json(identity);
      if (path === '/auth/login') identity = pending;
      if (path === '/auth/me/verify') identity = authenticated;
      if (path === '/auth/logout') identity = anonymous;
      return new Response(null, { status: 204 });
    };
    let actions;
    let signOut;
    function ActionsConsumer() {
      actions = useAccountActions();
      signOut = useSignOut();
      return null;
    }
    assert.throws(() => renderToString(createElement(ActionsConsumer)),
      /useAccountActions must be used within SessionProvider/);
    renderToString(createElement(SessionProvider, null, createElement(ActionsConsumer)));
    assert.equal(signOut, actions.signOut);

    assert.equal((await actions.signIn(credentials)).state, 'REGISTRATION_PENDING');
    assert.deepEqual(calls, ['/auth/login', '/auth/me']);

    calls.length = 0;
    await actions.confirm('VALID-CODE');
    assert.deepEqual(calls, ['/auth/me/verify', '/auth/me']);
    assert.deepEqual(identity, authenticated);

    failurePath = '/auth/logout';
    await assert.rejects(signOut(), /Rejected/);
    assert.deepEqual(identity, authenticated, 'failed logout must not change server identity');
    failurePath = undefined;
    await signOut();
    assert.deepEqual(identity, anonymous);

    failurePath = '/auth/login';
    const partial = await actions.signUp({ ...credentials, email: 'player@example.test' });
    assert.deepEqual(partial, { outcome: 'login-required', error: 'Rejected' });
    failurePath = '/auth/signup';
    await assert.rejects(actions.signUp({ ...credentials, email: 'player@example.test' }), /Rejected/);

    failurePath = undefined;
    assert.deepEqual(await actions.signUp({ ...credentials, email: 'player@example.test' }),
      { outcome: 'confirmation-required' });
  } finally {
    globalThis.fetch = originalFetch;
    if (originalWindow === undefined) delete globalThis.window;
    else globalThis.window = originalWindow;
    if (originalDocument === undefined) delete globalThis.document;
    else globalThis.document = originalDocument;
    await vite.close();
  }
});
