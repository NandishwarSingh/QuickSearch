import { useLayoutEffect, type RefObject } from "react";

export type Side = "top" | "bottom" | "left" | "right";
export type Align = "start" | "center" | "end";

/** Where to anchor: an element, or a point (for context menus). */
export type Anchor = RefObject<HTMLElement | null> | { x: number; y: number };

interface Options {
  open: boolean;
  side?: Side;
  align?: Align;
  offset?: number;
  padding?: number;
}

function rectOf(anchor: Anchor): DOMRect | null {
  if ("current" in anchor) return anchor.current?.getBoundingClientRect() ?? null;
  return new DOMRect(anchor.x, anchor.y, 0, 0);
}

/**
 * Places a floating element next to its anchor with position: fixed, flips to
 * the other side when it would leave the viewport, and clamps it inside. The
 * resolved placement is written to data-side and data-align.
 */
export function useAnchorPosition(anchor: Anchor, floating: RefObject<HTMLElement | null>, { open, side = "bottom", align = "start", offset = 6, padding = 8 }: Options) {
  useLayoutEffect(() => {
    if (!open) return;
    const place = () => {
      const el = floating.current;
      const a = rectOf(anchor);
      if (!el || !a) return;
      const f = el.getBoundingClientRect();
      const vw = window.innerWidth;
      const vh = window.innerHeight;
      let s: Side = side;
      const fits = (sd: Side) =>
        sd === "bottom" ? a.bottom + offset + f.height <= vh - padding
        : sd === "top" ? a.top - offset - f.height >= padding
        : sd === "right" ? a.right + offset + f.width <= vw - padding
        : a.left - offset - f.width >= padding;
      const opposite: Record<Side, Side> = { top: "bottom", bottom: "top", left: "right", right: "left" };
      if (!fits(s) && fits(opposite[s])) s = opposite[s];

      let top: number;
      let left: number;
      if (s === "bottom" || s === "top") {
        top = s === "bottom" ? a.bottom + offset : a.top - offset - f.height;
        left = align === "start" ? a.left : align === "end" ? a.right - f.width : a.left + a.width / 2 - f.width / 2;
      } else {
        left = s === "right" ? a.right + offset : a.left - offset - f.width;
        top = align === "start" ? a.top : align === "end" ? a.bottom - f.height : a.top + a.height / 2 - f.height / 2;
      }
      left = Math.max(padding, Math.min(left, vw - padding - f.width));
      top = Math.max(padding, Math.min(top, vh - padding - f.height));
      el.style.position = "fixed";
      el.style.top = `${Math.round(top)}px`;
      el.style.left = `${Math.round(left)}px`;
      el.dataset.side = s;
      el.dataset.align = align;
    };
    place();
    window.addEventListener("resize", place);
    window.addEventListener("scroll", place, true);
    return () => {
      window.removeEventListener("resize", place);
      window.removeEventListener("scroll", place, true);
    };
  }, [open, anchor, floating, side, align, offset, padding]);
}
