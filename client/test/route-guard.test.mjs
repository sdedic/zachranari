import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createElement } from 'react';
import { renderToString } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { createServer } from 'vite';
import config from '../vite.config.ts';

test('the root guard allows public pages during session checks and errors but blocks protected pages', async () => {
  const vite = await createServer({
    ...config,
    configFile: false,
    logLevel: 'silent',
    server: { middlewareMode: true, hmr: false, watch: null },
  });
  try {
    const { AppRoutes } = await vite.ssrLoadModule('/src/routing/AppRoutes.tsx');
    const { useSession } = await vite.ssrLoadModule('/src/auth');
    const { SessionContext } = await vite.ssrLoadModule('/src/auth/sessionController.ts');
    const { AccountActionsContext } = await vite.ssrLoadModule('/src/auth/account/AccountActionsContext.ts');
    const { FlashMessages } = await vite.ssrLoadModule('/src/feedback/FlashMessages.tsx');
    let session;
    const actions = { signIn() {}, signUp() {}, signOut() {}, confirm() {}, resend() {} };
    function SessionConsumer() {
      assert.equal(useSession(), session);
      return 'Shared session';
    }
    assert.throws(() => renderToString(createElement(SessionConsumer)),
      /useSession must be used within SessionProvider/);
    function render(path) {
      return renderToString(createElement(MemoryRouter, {
        basename: '/web/', initialEntries: ['/web' + path],
      }, createElement(SessionContext.Provider, { value: session },
        createElement(AccountActionsContext.Provider, { value: actions },
          createElement(FlashMessages, null, createElement(AppRoutes))))));
    }
    for (const sessionError of ['', 'Connection failed']) {
      session = { auth: null, loading: !sessionError, error: sessionError, refresh: async () => {} };
      assert.equal(renderToString(createElement(SessionContext.Provider, { value: session },
        createElement(SessionConsumer))), 'Shared session');
      assert.match(render('/'), /EVERY RESCUE STARTS WITH YOU/);
      for (const path of ['/profile', '/unknown-page', '/login', '/auth/login', '/auth/signup', '/auth/confirm', '/auth/unknown']) {
        const html = render(path);
        assert.match(html, sessionError ? /Reconnect to check access/ : /Checking sign-in/);
        assert.doesNotMatch(html, /site-header|Page not found|auth-panel/);
        if (sessionError) assert.match(html, /Retry connection/);
      }
    }
    session = {
      ...session,
      auth: { state: 'AUTHENTICATED', username: 'player', userId: 'player' },
      loading: false,
      error: '',
    };
    assert.match(render('/unknown-page'), /Page not found/);
    assert.match(render('/login'), /Page not found/);
    session.auth = { state: 'ANONYMOUS' };
    assert.match(render('/auth/login'), /auth-panel/);
    assert.match(render('/auth/unknown'), /Page not found/);
  } finally {
    await vite.close();
  }
});
