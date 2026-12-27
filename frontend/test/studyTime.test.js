import { test } from 'vitest';
import assert from 'node:assert/strict';
import { formatTime, parseMinutes, weekSummary } from '../src/features/profile/studyTime.js';

test('allows both limits of a daily time budget', () => {
  assert.equal(parseMinutes('1'), 1);
  assert.equal(parseMinutes('1440'), 1440);
});

test('allows spaces around an integer and leading zeros', () => {
  assert.equal(parseMinutes('  090 '), 90);
});

test('rejects empty, zero and out-of-range budgets', () => {
  for (const value of ['', '   ', '0', '000', '-1', '1441', '9999999']) {
    assert.equal(parseMinutes(value), null, JSON.stringify(value));
  }
});

test('rejects decimals, exponents and non-numeric text', () => {
  for (const value of ['1.5', '60.0', '1e2', '0x20', '9 0', '30 min']) {
    assert.equal(parseMinutes(value), null, value);
  }
});

test('formats minutes and whole hours with the right units', () => {
  assert.equal(formatTime(45), '45 min');
  assert.equal(formatTime(60), '1 hour');
  assert.equal(formatTime(120), '2 hours');
});

test('keeps remaining minutes in a mixed duration', () => {
  assert.equal(formatTime(61), '1 hour 1 min');
  assert.equal(formatTime(630), '10 hours 30 min');
});

test('copies a seven-day total with the trimmed role', () => {
  assert.equal(weekSummary('  Java Developer  ', 90),
    'Java Developer — 1 hour 30 min per day for 7 days (10 hours 30 min total).');
});

test('uses a generic label without a role and retains totals above 24 hours', () => {
  assert.equal(weekSummary('   ', 1440),
    'Study goal — 24 hours per day for 7 days (168 hours total).');
});
