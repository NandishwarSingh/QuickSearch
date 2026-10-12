"use client";
import { forwardRef, type InputHTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";

export interface SwitchProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "type"> {
  label: ReactNode;
  description?: ReactNode;
}

/** A real checkbox with role="switch", visually replaced by the track but still the thing you click and focus. */
export const Switch = forwardRef<HTMLInputElement, SwitchProps>(function Switch({ label, description, className, ...rest }, ref) {
  return (
    <label className={cx("hos-switch", className)} data-disabled={rest.disabled || undefined}>
      <span className="hos-switch__text">
        <span className="hos-switch__label">{label}</span>
        {description && <span className="hos-switch__description">{description}</span>}
      </span>
      <span className="hos-switch__control">
        <input ref={ref} type="checkbox" role="switch" className="hos-switch__input" {...rest} />
        <span className="hos-switch__track" aria-hidden="true">
          <span className="hos-switch__thumb" />
        </span>
      </span>
    </label>
  );
});
