"use client";
import { useCallback, useEffect, useRef, useState, type RefObject } from "react";
import { Portal, useAnchorPosition, usePresence, type Side } from "../../primitives";

const DELAY = 500;

/** Hover or focus a trigger to show its label. Returns props for the trigger and the bubble to render. */
export function useTooltip(anchorRef: RefObject<HTMLElement | null>, label: string, side: Side = "bottom") {
  const [open, setOpen] = useState(false);
  const timer = useRef<number | undefined>(undefined);

  const show = useCallback((immediate: boolean) => {
    window.clearTimeout(timer.current);
    if (immediate) setOpen(true);
    else timer.current = window.setTimeout(() => setOpen(true), DELAY);
  }, []);
  const hide = useCallback(() => {
    window.clearTimeout(timer.current);
    setOpen(false);
  }, []);
  useEffect(() => () => window.clearTimeout(timer.current), []);

  const triggerProps = {
    onPointerEnter: () => show(false),
    onPointerLeave: hide,
    onPointerDown: hide,
    onFocus: (e: React.FocusEvent<HTMLElement>) => {
      if (e.currentTarget.matches(":focus-visible")) show(true);
    },
    onBlur: hide,
    onKeyDown: (e: React.KeyboardEvent<HTMLElement>) => {
      if (e.key === "Escape" && open) {
        e.stopPropagation();
        hide();
      }
    },
  };
  const bubble = <TooltipBubble anchorRef={anchorRef} open={open} label={label} side={side} />;
  return { triggerProps, bubble };
}

function TooltipBubble({ anchorRef, open, label, side }: { anchorRef: RefObject<HTMLElement | null>; open: boolean; label: string; side: Side }) {
  const { mounted, state, ref } = usePresence<HTMLDivElement>(open);
  useAnchorPosition(anchorRef, ref, { open: mounted, side, align: "center", offset: 6 });
  if (!mounted) return null;
  return (
    <Portal>
      <div ref={ref} className="hos-tooltip" data-state={state} role="tooltip">
        {label}
      </div>
    </Portal>
  );
}
