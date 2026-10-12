import { useEffect, useRef, type RefObject } from "react";
import { pushLayer, type DismissReason } from "./layers";

interface Options {
  enabled: boolean;
  onDismiss: (reason: DismissReason) => void;
  /** The element that opened the layer. It counts as inside, so clicking it toggles instead of closing and reopening. */
  triggerRef?: RefObject<HTMLElement | null>;
}

export function useDismissable(ref: RefObject<HTMLElement | null>, { enabled, onDismiss, triggerRef }: Options) {
  const dismiss = useRef(onDismiss);
  dismiss.current = onDismiss;

  useEffect(() => {
    if (!enabled) return;
    return pushLayer({
      contains: (node) => !!ref.current?.contains(node) || !!triggerRef?.current?.contains(node),
      dismiss: (reason) => dismiss.current(reason),
    });
  }, [enabled, ref, triggerRef]);
}
