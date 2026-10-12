"use client";
import { forwardRef, useImperativeHandle, useRef, type ButtonHTMLAttributes } from "react";
import { cx } from "../../cx";
import { useTooltip } from "../tooltip/tooltip";
import type { Side } from "../../primitives";

export interface IconButtonProps extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, "aria-label"> {
  /** Required: an icon-only control needs an accessible name. Also shown as the tooltip. */
  label: string;
  /** Keyboard shortcut shown after the label in the tooltip. */
  shortcut?: string;
  variant?: "ghost" | "secondary";
  size?: "sm" | "md";
  tooltipSide?: Side;
}

export const IconButton = forwardRef<HTMLButtonElement, IconButtonProps>(function IconButton(
  { label, shortcut, variant = "ghost", size = "md", tooltipSide = "bottom", className, children, type, ...rest },
  ref,
) {
  const inner = useRef<HTMLButtonElement>(null);
  useImperativeHandle(ref, () => inner.current as HTMLButtonElement);
  const { triggerProps, bubble } = useTooltip(inner, shortcut ? `${label}  ${shortcut}` : label, tooltipSide);
  return (
    <>
      <button
        ref={inner}
        type={type ?? "button"}
        aria-label={label}
        className={cx("hos-icon-button", className)}
        data-variant={variant}
        data-size={size}
        data-disabled={rest.disabled || undefined}
        {...triggerProps}
        {...rest}
      >
        {children}
      </button>
      {bubble}
    </>
  );
});
