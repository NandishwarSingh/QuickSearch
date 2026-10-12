"use client";
import { forwardRef, type HTMLAttributes } from "react";
import { cx } from "../../cx";

export interface ProgressProps extends HTMLAttributes<HTMLDivElement> {
  label: string;
  /** 0 to 1. Leave out when the total isn't known. */
  value?: number;
  valueText?: string;
}

export const Progress = forwardRef<HTMLDivElement, ProgressProps>(function Progress({ label, value, valueText, className, ...rest }, ref) {
  const known = typeof value === "number";
  return (
    <div
      ref={ref}
      role="progressbar"
      aria-label={label}
      aria-valuemin={known ? 0 : undefined}
      aria-valuemax={known ? 100 : undefined}
      aria-valuenow={known ? Math.round((value ?? 0) * 100) : undefined}
      aria-valuetext={valueText}
      className={cx("hos-progress", className)}
      data-indeterminate={known ? undefined : ""}
      {...rest}
    >
      <div className="hos-progress__bar" style={known ? { transform: `scaleX(${Math.max(0, Math.min(1, value ?? 0))})` } : undefined} />
    </div>
  );
});
