import { stripText } from '../../inputText.js';

// SkillName also trims non-breaking spaces and the byte order mark.
const skillSpace = /[\s\u001c-\u001f]/u;
const invalid = /[\p{Cc}\p{Cs}]/u;
const aliases = new Map([
  ['react.js', 'react'], ['reactjs', 'react'], ['js', 'javascript'],
  ['springboot', 'spring boot'], ['rest api', 'rest apis'], ['rest', 'rest apis'],
  ['nodejs', 'node.js'],
]);

export function educationText(value) {
  return stripText(value);
}

export function skillText(value) {
  return stripText(value, skillSpace);
}

export function educationError(value) {
  const text = educationText(value);
  if (invalid.test(text)) return 'Use a single line without control characters.';
  if ([...text].length > 400) return 'Use at most 400 characters for education.';
}

export function skillKey(value) {
  const lower = value.toLowerCase();
  return aliases.get(lower) ?? lower;
}

function nameError(name) {
  if (!name) return 'Enter a skill name.';
  if (invalid.test(name)) return 'Use a single line without control characters.';
  if ([...name].length > 160) return 'Use at most 160 characters per skill.';
  if ([...skillKey(name)].length > 200) return 'Use a shorter skill name.';
}

export const skillSeparator = /[,;\t\r\n\u2028\u2029•|]/u;

export function reviewSkillList(skills, text) {
  // Avoid creating a large set of DOM nodes from an accidental document paste.
  if (text.length > 40_000) return { error: 'Paste a shorter list of skill names.' };
  const known = new Set(skills.map(skillKey));
  const additions = [];
  let duplicates = 0;
  let position = 0;
  for (const part of text.split(skillSeparator)) {
    const name = skillText(part).replace(/^[-*]\s+/u, '');
    if (!name || name === '-' || name === '*') continue;
    position++;
    const problem = nameError(name);
    if (problem) return { error: 'Check skill ' + position + '. ' + problem };
    if (!/[^\s\p{Cf}]/u.test(name)) return { error: 'Enter a visible name for skill ' + position + '.' };
    const key = skillKey(name);
    if (known.has(key)) {
      duplicates++;
    } else {
      known.add(key);
      additions.push(name);
      if (additions.length > 100) return { error: 'Review up to 100 new skills at a time.' };
    }
  }
  return { additions, duplicates };
}

export function updateSkill(skills, input, editing = null) {
  const name = skillText(input);
  const error = nameError(name);
  if (error) return { error };
  const key = skillKey(name);
  const duplicate = skills.findIndex((skill, i) => i !== editing && skillKey(skill) === key);
  if (duplicate !== -1) {
    if (editing === null) return { skills, note: 'That skill is already on your list.' };
    return { skills: skills.filter((_, i) => i !== editing), note: 'Equivalent skills merged.' };
  }
  if (editing !== null) {
    return { skills: skills.map((skill, i) => i === editing ? name : skill), note: 'Skill updated.' };
  }
  if (skills.length >= 100) return { error: 'You can save up to 100 skills. Remove one before adding another.' };
  return { skills: [...skills, name], note: 'Skill added.' };
}

export function sameProfile(saved, education, skills) {
  return (saved.education ?? '') === educationText(education) &&
    saved.skills.length === skills.length && skills.every((name) => saved.skills.includes(name));
}
