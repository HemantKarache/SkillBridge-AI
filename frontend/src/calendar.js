// Use UTC only to do arithmetic on calendar dates. Real study days can
// be 23 or 25 hours long, and the student's zone can differ from the device.
const dayMs = 86_400_000;

export function isCalendarDate(value) {
  if (!/^[1-9]\d{3}-\d{2}-\d{2}$/.test(value)) return false;
  const instant = Date.parse(value);
  return Number.isFinite(instant) && isoDay(instant) === value;
}

function isoDay(instant) {
  return new Date(instant).toISOString().slice(0, 10);
}

export function addDays(day, count) {
  return isoDay(Date.parse(day) + count * dayMs);
}

export function studyDays(today, deadline) {
  if (!isCalendarDate(today) || !isCalendarDate(deadline) || deadline < today) return null;
  return (Date.parse(deadline) - Date.parse(today)) / dayMs + 1;
}

export function deviceZone() {
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  if (zone === 'Asia/Calcutta') return 'Asia/Kolkata';
  return zone || 'UTC';
}

export function localDay(zone, now = new Date()) {
  if (!zone || zone.length > 64) return null;
  // Java ZoneId also permits fixed offsets that some browsers cannot format.
  const offset = /^(?:UTC|GMT|UT)?([+-])(\d{2}):(\d{2})(?::(\d{2}))?$/.exec(zone);
  if (offset) {
    const [, sign, hours, minutes, seconds = '0'] = offset;
    const total = hours * 3600 + minutes * 60 + Number(seconds);
    if (+minutes > 59 || +seconds > 59 || total > 18 * 3600) return null;
    return isoDay(now.getTime() + (sign === '-' ? -1 : 1) * total * 1000);
  }
  if (zone === 'Z' || zone === 'UT') return isoDay(now);
  try {
    const parts = new Intl.DateTimeFormat('en-US', {
      timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit',
    }).formatToParts(now);
    const get = (type) => parts.find((part) => part.type === type).value;
    return [get('year'), get('month'), get('day')].join('-');
  } catch {
    return null;
  }
}
