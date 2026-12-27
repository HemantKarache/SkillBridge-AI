// Keep typed text separate from the number used in the preview.
export function parseMinutes(text) {
  const trimmed = text.trim();
  if (!/^[0-9]+$/.test(trimmed)) return null;
  const minutes = Number(trimmed);
  return minutes >= 1 && minutes <= 1440 ? minutes : null;
}

export function formatTime(minutes) {
  const hours = Math.floor(minutes / 60);
  const remainder = minutes % 60;
  if (!hours) return remainder + ' min';
  const unit = hours === 1 ? ' hour' : ' hours';
  return hours + unit + (remainder ? ' ' + remainder + ' min' : '');
}

export function weekSummary(role, minutes) {
  const name = role.trim() || 'Study goal';
  return name + ' — ' + formatTime(minutes) + ' per day for 7 days (' +
    formatTime(minutes * 7) + ' total).';
}
