import { useEffect, useLayoutEffect, useRef, useState } from "react";

/**
 * Keeps an element mounted until its exit animation has finished. The
 * element gets data-state="open" or "closed"; CSS hangs enter and exit
 * keyframes on that, and the element unmounts on animationend.
 */
export function usePresence<T extends HTMLElement>(open: boolean) {
  const [mounted, setMounted] = useState(open);
  const ref = useRef<T>(null);

  useLayoutEffect(() => {
    if (open) setMounted(true);
  }, [open]);

  useEffect(() => {
    if (open || !mounted) return;
    const el = ref.current;
    if (!el) {
      setMounted(false);
      return;
    }
    const name = getComputedStyle(el).animationName;
    if (!name || name === "none") {
      setMounted(false);
      return;
    }
    const done = (event: AnimationEvent) => {
      if (event.target === el) setMounted(false);
    };
    el.addEventListener("animationend", done);
    return () => el.removeEventListener("animationend", done);
  }, [open, mounted]);

  return { mounted: open || mounted, state: (open ? "open" : "closed") as "open" | "closed", ref };
}
