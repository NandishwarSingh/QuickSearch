"use client";
import { forwardRef, type HTMLAttributes } from "react";
import { cx } from "../../cx";

/** A placeholder block. Size it to match exactly what will replace it. */
export const Skeleton = forwardRef<HTMLDivElement, HTMLAttributes<HTMLDivElement>>(function Skeleton({ className, ...rest }, ref) {
  return <div ref={ref} aria-hidden="true" className={cx("hos-skeleton", className)} {...rest} />;
});
