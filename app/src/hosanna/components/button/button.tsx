"use client";
import { forwardRef, type ButtonHTMLAttributes } from "react";
import { cx } from "../../cx";
import { Slot } from "../../primitives";

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "primary" | "secondary" | "ghost" | "danger";
  size?: "sm" | "md" | "lg";
  loading?: boolean;
  /** Render the single child (a link, say) with the button's styling instead of a <button>. */
  asChild?: boolean;
}

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  { variant = "secondary", size = "md", loading = false, asChild = false, className, disabled, children, type, ...rest },
  ref,
) {
  const shared = {
    className: cx("hos-button", className),
    "data-variant": variant,
    "data-size": size,
    "data-loading": loading || undefined,
    "data-disabled": disabled || loading || undefined,
  };
  if (asChild) {
    return (
      <Slot ref={ref} {...shared} {...rest}>
        {children}
      </Slot>
    );
  }
  return (
    <button ref={ref} type={type ?? "button"} disabled={disabled || loading} aria-busy={loading || undefined} {...shared} {...rest}>
      {loading && <span className="hos-button__spinner" aria-hidden="true" />}
      {children}
    </button>
  );
});
