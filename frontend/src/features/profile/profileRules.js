// Mirror ProfileUpdate and SkillName. Education uses Java strip(); pasted
// skill names also accept non-breaking spaces and the byte order mark.
const educationSpace = /[\u0009-\u000d\u001c-\u0020\u1680\u2000-\u2006\u2008-\u200a\u2028\u2029\u205f\u3000]/u;
const skillSpace = /[\s\u001c-\u001f]/u;
const invalid = /[\p{Cc}\p{Cs}]/u;
const aliases = new Map([
  ['react.js', 'react'], ['reactjs', 'react'], ['js', 'javascript'],
  ['springboot', 'spring boot'], ['rest api', 'rest apis'], ['rest', 'rest apis'],
  ['nodejs', 'node.js'],
]);

function strip(value, space) {
  let start = 0;
  let end = value.length;
  while (start < end && space.test(value[start])) start++;
  while (end > start && space.test(value[end - 1])) end--;
  return value.slice(start, end);
}

export function educationText(value) {
  return strip(value, educationSpace);
}

export function skillText(value) {
  return strip(value, skillSpace);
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

export function updateSkill(skills, input, editing = null) {
  const name = skillText(input);
  if (!name) return { error: 'Enter a skill name.' };
  if (invalid.test(name)) return { error: 'Use a single line without control characters.' };
  if ([...name].length > 160) return { error: 'Use at most 160 characters per skill.' };
  const key = skillKey(name);
  if ([...key].length > 200) return { error: 'Use a shorter skill name.' };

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
