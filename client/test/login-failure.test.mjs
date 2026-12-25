import assert from 'node:assert/strict';
import { test } from 'node:test';
import { parseLoginFailure, loginFailureMessage } from '../src/auth/account/loginFailure.ts';

for (const remainingAttempts of [1, 2, 4]) {
  test(`warns about the ${remainingAttempts} remaining password attempts`, () => {
    const failure = parseLoginFailure({ remainingAttempts, lockoutUntil: null });
    const noun = remainingAttempts === 1 ? 'attempt' : 'attempts';
    assert.equal(loginFailureMessage(failure),
      `The username or password is incorrect. ${remainingAttempts} ${noun} remaining before a temporary lockout.`);
  });
}

test('shows the server lockout time in the browser locale', () => {
  const lockoutUntil = '2026-12-04T15:00:00Z';
  const failure = parseLoginFailure({ remainingAttempts: 0, lockoutUntil });
  assert.equal(loginFailureMessage(failure), `Too many incorrect passwords. Try again after ${new Date(lockoutUntil).toLocaleString()}.`);
});

test('provides a lockout message even when the time is unavailable', () => {
  assert.match(loginFailureMessage(parseLoginFailure({ remainingAttempts: 0, lockoutUntil: 'invalid' })), /temporarily locked/);
});

for (const payload of [null, {}, { remainingAttempts: null }, { remainingAttempts: -1 }, { remainingAttempts: 1.5 }, { remainingAttempts: '2' }]) {
  test(`uses the generic error when no valid count is provided: ${JSON.stringify(payload)}`, () => {
    assert.equal(loginFailureMessage(parseLoginFailure(payload)), 'The username or password is incorrect.');
  });
}
