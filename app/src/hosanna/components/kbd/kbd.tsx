"use client";
import { forwardRef, type HTMLAttributes } from "react";
import { cx } from "../../cx";

export const Kbd = forwardRef<HTMLElement, HTMLAttributes<HTMLElement>>(function Kbd({ className, ...rest }, ref) {
  return <kbd ref={ref} className={cx("hos-kbd", className)} {...rest} />;
});
