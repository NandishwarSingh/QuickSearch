"use client";
import { createContext, forwardRef, useContext, useId, type InputHTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";

interface FieldState {
  id: string;
  describedBy?: string;
  invalid: boolean;
  required: boolean;
}

const FieldContext = createContext<FieldState | null>(null);

export interface FieldProps {
  label: ReactNode;
  hint?: ReactNode;
  error?: ReactNode;
  required?: boolean;
  id?: string;
  className?: string;
  children: ReactNode;
}

/**
 * Wires a label, hint and error to the control inside it: the control gets
 * its id, aria-describedby, aria-invalid and aria-required from context.
 * The error region is always in the tree so a new message is announced.
 */
export function Field({ label, hint, error, required = false, id, className, children }: FieldProps) {
  const auto = useId();
  const inputId = id ?? `field-${auto}`;
  const hintId = hint ? `${inputId}-hint` : undefined;
  const errorId = `${inputId}-error`;
  const describedBy = [hintId, error ? errorId : undefined].filter(Boolean).join(" ") || undefined;
  return (
    <FieldContext.Provider value={{ id: inputId, describedBy, invalid: !!error, required }}>
      <div className={cx("hos-field", className)} data-invalid={error ? "" : undefined}>
        <label className="hos-field__label" htmlFor={inputId}>
          {label}
          {required && <span className="hos-field__required" aria-hidden="true"> *</span>}
        </label>
        {children}
        {hint && (
          <p className="hos-field__hint" id={hintId}>
            {hint}
          </p>
        )}
        <p className="hos-field__error" id={errorId} role="alert">
          {error}
        </p>
      </div>
    </FieldContext.Provider>
  );
}

export type InputProps = InputHTMLAttributes<HTMLInputElement>;

export const Input = forwardRef<HTMLInputElement, InputProps>(function Input({ className, id, ...rest }, ref) {
  const field = useContext(FieldContext);
  return (
    <input
      ref={ref}
      id={id ?? field?.id}
      aria-describedby={field?.describedBy}
      aria-invalid={field?.invalid || undefined}
      aria-required={field?.required || undefined}
      className={cx("hos-input", className)}
      {...rest}
    />
  );
});
