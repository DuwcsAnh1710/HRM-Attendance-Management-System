import { useId } from 'react';
import './FormControls.css';

export function Input({
  id,
  label,
  required = false,
  error = '',
  hint = '',
  className = '',
  ...rest
}) {
  const autoId = useId();
  const inputId = id || autoId;
  const errId = `${inputId}-err`;
  const hintId = `${inputId}-hint`;

  return (
    <div className={`field ${className}`}>
      {label && (
        <label className="field-label" htmlFor={inputId}>
          {label}
          {required && <span className="field-required" aria-hidden="true">*</span>}
        </label>
      )}
      <input
        id={inputId}
        className={`field-control ${error ? 'field-control--error' : ''}`}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? errId : hint ? hintId : undefined}
        required={required}
        {...rest}
      />
      {error && (
        <span id={errId} className="field-error" role="alert">
          {error}
        </span>
      )}
      {!error && hint && (
        <span id={hintId} className="field-hint">
          {hint}
        </span>
      )}
    </div>
  );
}

export function Select({
  id,
  label,
  required = false,
  error = '',
  hint = '',
  children,
  className = '',
  ...rest
}) {
  const autoId = useId();
  const selectId = id || autoId;
  const errId = `${selectId}-err`;

  return (
    <div className={`field ${className}`}>
      {label && (
        <label className="field-label" htmlFor={selectId}>
          {label}
          {required && <span className="field-required" aria-hidden="true">*</span>}
        </label>
      )}
      <select
        id={selectId}
        className={`field-control ${error ? 'field-control--error' : ''}`}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? errId : undefined}
        required={required}
        {...rest}
      >
        {children}
      </select>
      {error && (
        <span id={errId} className="field-error" role="alert">
          {error}
        </span>
      )}
      {!error && hint && <span className="field-hint">{hint}</span>}
    </div>
  );
}

export function Textarea({
  id,
  label,
  required = false,
  error = '',
  hint = '',
  className = '',
  ...rest
}) {
  const autoId = useId();
  const areaId = id || autoId;
  const errId = `${areaId}-err`;

  return (
    <div className={`field ${className}`}>
      {label && (
        <label className="field-label" htmlFor={areaId}>
          {label}
          {required && <span className="field-required" aria-hidden="true">*</span>}
        </label>
      )}
      <textarea
        id={areaId}
        className={`field-control field-control--textarea ${error ? 'field-control--error' : ''}`}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? errId : undefined}
        required={required}
        {...rest}
      />
      {error && (
        <span id={errId} className="field-error" role="alert">
          {error}
        </span>
      )}
      {!error && hint && <span className="field-hint">{hint}</span>}
    </div>
  );
}
