import { useCallback, useRef, type KeyboardEvent, type RefObject } from "react";

interface Options {
  orientation?: "horizontal" | "vertical" | "both";
  loop?: boolean;
}

/**
 * Arrow-key navigation between the [data-hos-item] elements inside a
 * container, with Home/End and typeahead (data-hos-label overrides the text
 * that is matched). Only the focused item is in the tab order.
 */
export function useRovingFocus(container: RefObject<HTMLElement | null>, { orientation = "vertical", loop = true }: Options = {}) {
  const typed = useRef("");
  const typedAt = useRef(0);

  const items = useCallback(() => {
    const root = container.current;
    if (!root) return [] as HTMLElement[];
    return Array.from(root.querySelectorAll<HTMLElement>("[data-hos-item]")).filter(
      (el) => !el.hasAttribute("data-disabled") && el.getAttribute("aria-disabled") !== "true",
    );
  }, [container]);

  const focusItem = useCallback(
    (el: HTMLElement | undefined) => {
      if (!el) return;
      for (const item of items()) item.tabIndex = item === el ? 0 : -1;
      el.focus();
    },
    [items],
  );

  const onKeyDown = useCallback(
    (event: KeyboardEvent<HTMLElement>) => {
      const list = items();
      if (list.length === 0) return;
      const index = list.indexOf(document.activeElement as HTMLElement);
      const prevKeys = orientation === "horizontal" ? ["ArrowLeft"] : orientation === "vertical" ? ["ArrowUp"] : ["ArrowUp", "ArrowLeft"];
      const nextKeys = orientation === "horizontal" ? ["ArrowRight"] : orientation === "vertical" ? ["ArrowDown"] : ["ArrowDown", "ArrowRight"];
      let target: HTMLElement | undefined;
      if (nextKeys.includes(event.key)) {
        target = index + 1 < list.length ? list[index + 1] : loop ? list[0] : list[index];
      } else if (prevKeys.includes(event.key)) {
        target = index > 0 ? list[index - 1] : loop ? list[list.length - 1] : list[index];
      } else if (event.key === "Home") {
        target = list[0];
      } else if (event.key === "End") {
        target = list[list.length - 1];
      } else if (event.key.length === 1 && !event.metaKey && !event.ctrlKey && !event.altKey) {
        const now = Date.now();
        typed.current = now - typedAt.current > 600 ? event.key.toLowerCase() : typed.current + event.key.toLowerCase();
        typedAt.current = now;
        const label = (el: HTMLElement) => (el.dataset.hosLabel ?? el.textContent ?? "").trim().toLowerCase();
        const ordered = [...list.slice(index + 1), ...list.slice(0, index + 1)];
        target = ordered.find((el) => label(el).startsWith(typed.current));
        if (!target) return;
      } else {
        return;
      }
      event.preventDefault();
      focusItem(target);
    },
    [items, focusItem, orientation, loop],
  );

  return { onKeyDown, focusItem, items };
}
