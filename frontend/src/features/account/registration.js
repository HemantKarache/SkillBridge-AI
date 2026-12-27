// Match Account.normalizeEmail and RegistrationRules in the identity module.
// Java's strip() and isBlank() exclude non-breaking spaces.
const whitespace = /[\u0009-\u000d\u001c-\u0020\u1680\u2000-\u2006\u2008-\u200a\u2028\u2029\u205f\u3000]/u;
const atom = /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+$/;
const label = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/;

export function emailKey(value) {
  let start = 0;
  let end = value.length;
  while (start < end && whitespace.test(value[start])) start++;
  while (end > start && whitespace.test(value[end - 1])) end--;
  return value.slice(start, end).toLowerCase();
}

export function emailError(value) {
  const email = emailKey(value);
  if (!email) return 'Enter your email address.';
  if (email.length > 254) return 'Use an email address with at most 254 characters.';
  const [local, domain, extra] = email.split('@');
  if (extra !== undefined || !domain || local.length > 64 ||
      !local.split('.').every((part) => atom.test(part)) || !domain.includes('.') ||
      !domain.split('.').every((part) => label.test(part))) {
    return 'Enter a valid email address, such as you@example.com.';
  }
}

export function passwordError(value) {
  let length = 0;
  let blank = true;
  // Count Unicode code points. A supplementary character takes two UTF-16 units.
  for (const character of value) {
    if (/[\ud800-\udfff]/u.test(character)) return 'Replace the invalid character in your password.';
    if (!whitespace.test(character)) blank = false;
    length++;
    if (length > 128) return 'Use at most 128 characters.';
  }
  if (!length) return 'Enter a password.';
  if (blank) return 'Use more than just spaces.';
  if (length < 15) return 'Use at least 15 characters.';
}
