import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { test } from 'node:test';
import { createServer as createViteServer } from 'vite';
import config from '../vite.config.ts';

test('/web pages stay local while root REST paths and resource requests reach the backend', async () => {
  const requests = [];
  const cookies = new Map();
  const backend = createServer((request, response) => {
    requests.push({ method: request.method, path: request.url });
    cookies.set(request.url, request.headers.cookie);
    if (request.url.startsWith('/web/private') && !request.headers.cookie) {
      response.writeHead(401);
      response.end();
      return;
    }
    response.writeHead(request.method === 'POST' ? 201 : 200, { 'Content-Type': 'application/json' });
    response.end(JSON.stringify({ api: true }));
  });
  backend.listen(0, '127.0.0.1');
  await once(backend, 'listening');
  const target = `http://127.0.0.1:${backend.address().port}`;
  let vite;
  try {
    const proxy = Object.fromEntries(Object.entries(config.server.proxy).map(([path, options]) =>
      [path, typeof options === 'string' ? target : { ...options, target }]));
    vite = await createViteServer({ ...config, configFile: false, logLevel: 'silent',
      server: { ...config.server, port: 0, proxy } });
    await vite.listen();
    const origin = `http://127.0.0.1:${vite.httpServer.address().port}`;
    for (const path of ['/web/', '/web/auth/login', '/web/auth/signup', '/web/auth/signup/', '/web/auth/signup?from=profile', '/web/auth/confirm', '/web/profile', '/web/unknown-page']) {
      const response = await fetch(origin + path);
      assert.equal(response.status, 200, path);
      assert.match(await response.text(), /<div id="root">/, path);
    }
    assert.deepEqual(requests, [], 'page requests must not reach the API');
    const signup = await fetch(origin + '/auth/signup', { method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'test-token' }, body: '{}' });
    assert.equal(signup.status, 201);
    assert.deepEqual(await signup.json(), { api: true });
    for (const path of ['/auth/signup', '/users/player/confirmations', '/auth/me', '/users/player']) {
      const response = await fetch(origin + path);
      assert.deepEqual(await response.json(), { api: true });
    }
    const publicResource = await fetch(origin + '/web/resources/public.txt');
    assert.deepEqual(await publicResource.json(), { api: true });
    const privateResource = await fetch(origin + '/web/private/graphics/player.txt');
    assert.equal(privateResource.status, 401);
    const authorizedResource = await fetch(origin + '/web/private/graphics/player.txt', {
      headers: { Cookie: 'JSESSIONID=confirmed-session' },
    });
    assert.deepEqual(await authorizedResource.json(), { api: true });
    assert.equal(cookies.get('/web/private/graphics/player.txt'), 'JSESSIONID=confirmed-session');
    assert.deepEqual(requests, [
      { method: 'POST', path: '/auth/signup' },
      { method: 'GET', path: '/auth/signup' },
      { method: 'GET', path: '/users/player/confirmations' },
      { method: 'GET', path: '/auth/me' },
      { method: 'GET', path: '/users/player' },
      { method: 'GET', path: '/web/resources/public.txt' },
      { method: 'GET', path: '/web/private/graphics/player.txt' },
      { method: 'GET', path: '/web/private/graphics/player.txt' },
    ]);
  } finally {
    if (vite) await vite.close();
    await new Promise(resolve => backend.close(resolve));
  }
});
