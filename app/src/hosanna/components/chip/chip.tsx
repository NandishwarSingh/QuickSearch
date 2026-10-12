"use client";
import { forwardRef, type InputHTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";

export interface ToggleChipProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "type"> {
  label: ReactNode;
  icon?: ReactNode;
}

/** A filter that can be on or off. A real checkbox underneath. */
export const ToggleChip = forwardRef<HTMLInputElement, ToggleChipProps>(function ToggleChip({ label, icon, className, checked, ...rest }, ref) {
  return (
    <label className={cx("hos-chip", className)} data-state={checked ? "on" : "off"}>
      <input ref={ref} type="checkbox" className="hos-chip__input" checked={checked} {...rest} />
      {icon && <span className="hos-chip__icon" aria-hidden="true">{icon}</span>}
      <span className="hos-chip__label">{label}</span>
    </label>
  );
});
