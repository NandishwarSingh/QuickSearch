"use client";
import { forwardRef, type HTMLAttributes } from "react";
import { cx } from "../../cx";

export interface BadgeProps extends HTMLAttributes<HTMLSpanElement> {
  tone?: "neutral" | "accent" | "success" | "warning" | "danger";
  /** Show the small status dot. Tone is never carried by colour alone; the text says it too. */
  dot?: boolean;
}

export const Badge = forwardRef<HTMLSpanElement, BadgeProps>(function Badge({ tone = "neutral", dot = true, className, children, ...rest }, ref) {
  return (
    <span ref={ref} className={cx("hos-badge", className)} data-tone={tone} data-dot={dot || undefined} {...rest}>
      {children}
    </span>
  );
});
