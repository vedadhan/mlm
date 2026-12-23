import { useId } from 'react';

import cx from '@/utils/cx';

import styles from './Form.module.scss';

function Field({ label, error, hint, id, required, className, children }) {
  return (
    <div className={cx(styles.field, className)}>
      {label && (
        <label htmlFor={id} className={styles.label}>
          {label}
          {required && <span className={styles.required}> *</span>}
        </label>
      )}
      {children}
      {error ? (
        <span className={styles.error} role="alert">
          {error}
        </span>
      ) : (
        hint && <span className={styles.hint}>{hint}</span>
      )}
    </div>
  );
}

export function TextField({ label, error, hint, className, prefix, ...inputProps }) {
  const id = useId();
  return (
    <Field
      label={label}
      error={error}
      hint={hint}
      id={id}
      required={inputProps.required}
      className={className}
    >
      <div className={cx(styles.control, error && styles.invalid, inputProps.readOnly && styles.readOnly)}>
        {prefix && <span className={styles.prefix}>{prefix}</span>}
        <input id={id} aria-invalid={Boolean(error)} {...inputProps} />
      </div>
    </Field>
  );
}

export function SelectField({ label, error, hint, className, options, placeholder, ...selectProps }) {
  const id = useId();
  return (
    <Field
      label={label}
      error={error}
      hint={hint}
      id={id}
      required={selectProps.required}
      className={className}
    >
      <div className={cx(styles.control, styles.select, error && styles.invalid)}>
        <select id={id} aria-invalid={Boolean(error)} {...selectProps}>
          {placeholder && <option value="">{placeholder}</option>}
          {options.map((option) => {
            const { value, label: text } =
              typeof option === 'string' ? { value: option, label: option } : option;
            return (
              <option key={value} value={value}>
                {text}
              </option>
            );
          })}
        </select>
      </div>
    </Field>
  );
}

export function TextAreaField({ label, error, hint, className, ...textareaProps }) {
  const id = useId();
  return (
    <Field
      label={label}
      error={error}
      hint={hint}
      id={id}
      required={textareaProps.required}
      className={className}
    >
      <div className={cx(styles.control, styles.textarea, error && styles.invalid)}>
        <textarea id={id} rows={4} aria-invalid={Boolean(error)} {...textareaProps} />
      </div>
    </Field>
  );
}

export function CheckboxField({ label, ...inputProps }) {
  return (
    <label className={styles.checkbox}>
      <input type="checkbox" {...inputProps} />
      <span>{label}</span>
    </label>
  );
}

// Responsive grid for form fields: 1 column on mobile, `columns` from tablet up
export function FormGrid({ columns = 2, children }) {
  return (
    <div className={styles.grid} style={{ '--columns': columns }}>
      {children}
    </div>
  );
}

export function FormSection({ title, children }) {
  return (
    <fieldset className={styles.section}>
      <legend className={styles.sectionTitle}>{title}</legend>
      {children}
    </fieldset>
  );
}

export function FormActions({ children }) {
  return <div className={styles.actions}>{children}</div>;
}
