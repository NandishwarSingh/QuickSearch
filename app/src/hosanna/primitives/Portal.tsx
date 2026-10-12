"use client";
import { createPortal } from "react-dom";
import type { ReactNode } from "react";

/** Renders children at the end of <body>, outside any clipping or stacking context. */
export function Portal({ children }: { children: ReactNode }) {
  return createPortal(children, document.body);
}
