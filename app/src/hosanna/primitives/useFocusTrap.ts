import { useEffect, type RefObject } from "react";
import { tabbables } from "./focusable";

const traps: HTMLElement[] = [];

/**
 * Keeps keyboard focus inside a layer while it is open: focus moves in on
 * open, Tab wraps at both ends, focus that lands outside without a keypress
 * (find-in-page, autofill, a stray .focus()) is pulled back, and on close
 * focus returns to whatever had it before.
 */
export function useFocusTrap(ref: RefObject<HTMLElement | null>, enabled: boolean) {
  useEffect(() => {
    const root = ref.current;
    if (!enabled || !root) return;
    const previous = document.activeElement as HTMLElement | null;
    traps.push(root);

    const first = root.querySelector<HTMLElement>("[data-hos-autofocus]") ?? tabbables(root)[0] ?? root;
    if (first === root && !root.hasAttribute("tabindex")) root.setAttribute("tabindex", "-1");
    requestAnimationFrame(() => first.focus({ preventScroll: true }));

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "Tab" || traps[traps.length - 1] !== root) return;
      const items = tabbables(root);
      if (items.length === 0) {
        event.preventDefault();
        return;
      }
      const head = items[0];
      const tail = items[items.length - 1];
      if (event.shiftKey && document.activeElement === head) {
        event.preventDefault();
        tail.focus();
      } else if (!event.shiftKey && document.activeElement === tail) {
        event.preventDefault();
        head.focus();
      }
    };
    const onFocusIn = (event: FocusEvent) => {
      if (traps[traps.length - 1] !== root) return;
      const target = event.target as Node;
      if (!root.contains(target)) (tabbables(root)[0] ?? root).focus({ preventScroll: true });
    };
    document.addEventListener("keydown", onKeyDown, true);
    document.addEventListener("focusin", onFocusIn);
    return () => {
      document.removeEventListener("keydown", onKeyDown, true);
      document.removeEventListener("focusin", onFocusIn);
      const i = traps.indexOf(root);
      if (i >= 0) traps.splice(i, 1);
      if (previous && document.contains(previous)) previous.focus({ preventScroll: true });
    };
  }, [enabled, ref]);
}
