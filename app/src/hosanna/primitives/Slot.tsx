"use client";
import { cloneElement, forwardRef, isValidElement, type HTMLAttributes, type ReactNode } from "react";

/** Passes its props onto its single child instead of rendering an element of its own (the asChild pattern). */
export const Slot = forwardRef<HTMLElement, HTMLAttributes<HTMLElement> & { children?: ReactNode }>(function Slot({ children, ...props }, ref) {
  if (!isValidElement<Record<string, unknown>>(children)) return null;
  const childProps = children.props;
  const className = [props.className, childProps.className].filter(Boolean).join(" ") || undefined;
  return cloneElement(children, { ...props, ...childProps, className, ref } as Record<string, unknown>);
});
