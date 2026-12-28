// @vitest-environment node
import { expect, test } from 'vitest';
import { educationError, educationText, sameProfile, skillKey, updateSkill } from '../src/features/profile/profileRules.js';

test('strips education like Java and counts supplementary characters once', () => {
  expect(educationText(' \t BE Computer Engineering\u2002')).toBe('BE Computer Engineering');
  expect(educationText('\u00a0BE\u00a0')).toBe('\u00a0BE\u00a0');
  expect(educationError('  ' + '🎓'.repeat(400))).toBeUndefined();
  expect(educationError('🎓'.repeat(401))).toMatch(/400/);
});

test.each(['a\tb', 'a\u007fb', 'a\u009fb', 'a\ud800b'])('rejects invalid text in both fields (%#)', (value) => {
  expect(educationError(value)).toBeTruthy();
  expect(updateSkill([], value).error).toBeTruthy();
});

test('resolves the seven server aliases by whole name and preserves unrelated skills', () => {
  const names = ['React.js', 'ReactJS', 'JS', 'SpringBoot', 'REST API', 'REST', 'NodeJS', 'Java', 'C++', 'constructor'];
  expect(names.map(skillKey)).toEqual([
    'react', 'react', 'javascript', 'spring boot', 'rest apis', 'rest apis', 'node.js', 'java', 'c++', 'constructor',
  ]);
});

test('trims pasted skill names and keeps the original spelling for a duplicate', () => {
  const { skills } = updateSkill([], '\ufeff \u00a0React.js\u001c');
  expect(skills).toEqual(['React.js']);
  expect(updateSkill(skills, 'REACT').skills).toBe(skills);
  expect(updateSkill(skills, '\u00a0').error).toBeTruthy();
});

test('renames a spelling or merges two skills without losing the existing one', () => {
  expect(updateSkill(['Java', 'React.js'], 'React', 1).skills).toEqual(['Java', 'React']);
  expect(updateSkill(['Java', 'React.js'], 'React', 0).skills).toEqual(['React.js']);
});

test('limits both entered names and expanded matching keys by Unicode code point', () => {
  const long = '🚀'.repeat(160);
  expect(updateSkill([], long).skills).toEqual([long]);
  expect(updateSkill([], long + 'x').error).toMatch(/160/);
  expect(updateSkill([], 'İ'.repeat(100)).skills).toHaveLength(1);
  expect(updateSkill([], 'İ'.repeat(101)).error).toBeTruthy();
});

test('allows rename and equivalent names at capacity but rejects a 101st skill', () => {
  const full = Array.from({ length: 100 }, (_, i) => 'Skill ' + i);
  expect(updateSkill(full, 'Added').error).toMatch(/100/);
  expect(updateSkill(full, 'skill 1').skills).toBe(full);
  expect(updateSkill(full, 'Renamed', 99).skills[99]).toBe('Renamed');
});

test('ignores order and outer education whitespace, but detects changed spelling', () => {
  const saved = { education: null, skills: ['Java', 'React'] };
  expect(sameProfile(saved, '  ', ['React', 'Java'])).toBe(true);
  expect(sameProfile(saved, '', ['Java', 'React.js'])).toBe(false);
});
