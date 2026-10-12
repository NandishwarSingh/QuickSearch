"use client";
import { forwardRef, type SelectHTMLAttributes } from "react";
import { cx } from "../../cx";

export interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  /** Shown before the value inside the control, e.g. "Sort". The select still needs an accessible name. */
  prefix?: string;
}

/** The native select, styled. Keyboard, screen readers and the OS picker all come for free. */
export const Select = forwardRef<HTMLSelectElement, SelectProps>(function Select({ prefix, className, children, ...rest }, ref) {
  return (
    <span className={cx("hos-select", className)} data-disabled={rest.disabled || undefined}>
      {prefix && <span className="hos-select__prefix" aria-hidden="true">{prefix}</span>}
      <select ref={ref} className="hos-select__native" {...rest}>
        {children}
      </select>
      <svg className="hos-select__chevron" viewBox="0 0 16 16" aria-hidden="true">
        <path d="M4.5 6.5 8 10l3.5-3.5" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
    </span>
  );
});
