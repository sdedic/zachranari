import assert from 'node:assert/strict';
import { test } from 'node:test';
import { SessionController } from '../src/auth/sessionController.ts';

const anonymous = { state: 'ANONYMOUS' };
const authenticated = { state: 'AUTHENTICATED', username: 'player', userId: 'player' };
function deferred() {
  let resolve, reject;
  const promise = new Promise((yes, no) => { resolve = yes; reject = no; });
  return { promise, resolve, reject };
}

test('a refresh started before an account mutation cannot overwrite its identity', async () => {
  const old = deferred();
  const session = new SessionController(() => old.promise);
  const { refresh } = session.getSnapshot();
  assert.equal(refresh, session.refresh);
  const checking = refresh();
  await session.mutate(async setIdentity => setIdentity(authenticated));
  old.resolve(anonymous);
  await checking;
  assert.deepEqual(session.getSnapshot(), { auth: authenticated, loading: false, error: '', refresh: session.refresh });
});

test('only the newest overlapping refresh can publish its result', async () => {
  const old = deferred();
  const latest = deferred();
  let reads = 0;
  const session = new SessionController(() => ++reads === 1 ? old.promise : latest.promise);
  const first = session.refresh();
  const second = session.refresh();
  latest.resolve(authenticated);
  await second;
  old.resolve(anonymous);
  await first;
  assert.equal(session.getSnapshot().auth, authenticated);
});

test('a failed refresh preserves identity and a subsequent anonymous response replaces it', async () => {
  let fail = true;
  const session = new SessionController(async () => {
    if (fail) throw new Error('Offline');
    return anonymous;
  });
  await session.mutate(async setIdentity => setIdentity(authenticated));
  await session.refresh();
  assert.equal(session.getSnapshot().auth, authenticated);
  assert.ok(session.getSnapshot().error);
  fail = false;
  await session.refresh();
  assert.deepEqual(session.getSnapshot(), { auth: anonymous, loading: false, error: '', refresh: session.refresh });
});

test('account mutations exclude other mutations and refreshes until they finish', async () => {
  const pending = deferred();
  let reads = 0;
  const session = new SessionController(async () => { reads++; return anonymous; });
  const first = session.mutate(async setIdentity => { await pending.promise; setIdentity(authenticated); });
  await assert.rejects(session.mutate(async () => {}), /Another account operation/);
  await session.refresh();
  assert.equal(reads, 0);
  pending.resolve();
  await first;
  assert.equal(session.getSnapshot().auth, authenticated);
});

test('a failed mutation reconciles identity after interrupting initial resolution', async () => {
  const old = deferred();
  let reads = 0;
  const session = new SessionController(() => ++reads === 1 ? old.promise : Promise.resolve(anonymous));
  const bootstrap = session.refresh();
  await assert.rejects(session.mutate(async () => { throw new Error('Login failed'); }), /Login failed/);
  old.resolve(authenticated);
  await bootstrap;
  assert.equal(reads, 2);
  assert.deepEqual(session.getSnapshot(), { auth: anonymous, loading: false, error: '', refresh: session.refresh });
});

test('cancelling a refresh suppresses errors from an obsolete request', async () => {
  const pending = deferred();
  const session = new SessionController(() => pending.promise);
  const refresh = session.refresh();
  session.cancelRefresh();
  pending.reject(new Error('Aborted'));
  await refresh;
  assert.equal(session.getSnapshot().error, '');
});


test('a successful account operation that leaves identity unchanged needs no extra session check', async () => {
  let reads = 0;
  const session = new SessionController(async () => { reads++; return authenticated; });
  await session.refresh();
  await session.mutate(async () => 'confirmation email queued');
  assert.equal(reads, 1);
  assert.equal(session.getSnapshot().auth, authenticated);
});
