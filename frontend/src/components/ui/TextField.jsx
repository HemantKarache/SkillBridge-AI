import { useId } from 'react';
import Alert from './Alert.jsx';

export default function TextField({
  id,
  label,
  optional = false,
  hideLabel = false,
  unit,
  endAction,
  error,
  className = '',
  'aria-describedby': describedBy,
  ...inputProps
}) {
  const generatedId = useId();
  const fieldId = id ?? generatedId;
  const unitId = unit && `${fieldId}-unit`;
  const errorId = error && `${fieldId}-error`;
  const descriptions = [describedBy, unitId, errorId].filter(Boolean).join(' ');
  const classes = ['field', unit && 'pr-[95px]', endAction && 'pr-13', className].filter(Boolean).join(' ');

  return (
    <>
      <label className={hideLabel ? 'sr-only' : 'field-label'} htmlFor={fieldId}>
        {label} {optional && <span className="font-normal text-muted">(optional)</span>}
      </label>
      <div className="relative">
        <input
          {...inputProps}
          id={fieldId}
          className={classes}
          aria-invalid={Boolean(error)}
          aria-describedby={descriptions || undefined}
        />
        {unit && (
          <span id={unitId} className="pointer-events-none absolute top-3 right-3.75 text-muted">
            {unit}
          </span>
        )}
        {endAction && <div className="absolute inset-y-0 right-0 flex items-center">{endAction}</div>}
      </div>
      {error && (
        <Alert id={errorId} variant="error" className="mt-1.75 text-[0.92rem]">
          {error}
        </Alert>
      )}
    </>
  );
}
