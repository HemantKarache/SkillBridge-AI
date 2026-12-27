// @vitest-environment node
import { expect, test } from 'vitest';
import { emailError, emailKey, passwordError } from '../src/features/account/registration.js';

test('normalises an email like Account, retaining dots and plus tags', () => {
  const address = '\u2002 Student.Lab+Bridge@Example.TEST \t';
  expect(emailKey(address)).toBe('student.lab+bridge@example.test');
  expect(emailError(address)).toBeUndefined();
  expect(emailError("dev'o@sub-domain.example.test")).toBeUndefined();
});

test('checks the local part, domain labels and total email length separately', () => {
  const label = 'x'.repeat(63);
  const local = 's'.repeat(64);
  const address = local + '@' + label + '.' + label + '.' + 'a'.repeat(61);
  expect(address).toHaveLength(254);
  expect(emailError(address)).toBeUndefined();
  expect(emailError(address + 'a')).toBeTruthy();
  expect(emailError(local + 's@example.test')).toBeTruthy();
  expect(emailError('a@' + label + 'x.test')).toBeTruthy();
});

test('rejects malformed addresses including empty atoms and invalid DNS labels', () => {
  for (const value of [
    '', 'no-domain', 'a@b@c.test', '@example.test', 'a b@one.test', 'ab@host',
    'a..b@one.test', 'a@-one.test', 'a@one-.test', 'a@one..test', 'a@one.test.',
    'é@one.test', '\u00a0a@one.test',
  ]) {
    expect(emailError(value), value).toBeTruthy();
  }
});

test('counts supplementary characters once at both password limits', () => {
  expect(passwordError('🌱'.repeat(14))).toBeTruthy();
  expect(passwordError('🌱'.repeat(15))).toBeUndefined();
  expect(passwordError('🌱'.repeat(128))).toBeUndefined();
  expect(passwordError('🌱'.repeat(129))).toBeTruthy();
});

test('preserves outer spaces but rejects blank or malformed passwords', () => {
  expect(passwordError(' 1234567890123 ')).toBeUndefined();
  expect(passwordError(' '.repeat(15))).toBeTruthy();
  expect(passwordError('\u2003'.repeat(15))).toBeTruthy();
  expect(passwordError('x'.repeat(15) + '\ud800')).toBeTruthy();
  expect(passwordError('\udfff' + 'x'.repeat(15))).toBeTruthy();
});
