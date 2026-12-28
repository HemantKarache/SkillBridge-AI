// Java String.strip() leaves non-breaking spaces intact.
const whitespace = /[\u0009-\u000d\u001c-\u0020\u1680\u2000-\u2006\u2008-\u200a\u2028\u2029\u205f\u3000]/u;

export function stripText(value, space = whitespace) {
  let start = 0;
  let end = value.length;
  while (start < end && space.test(value[start])) start++;
  while (end > start && space.test(value[end - 1])) end--;
  return value.slice(start, end);
}
