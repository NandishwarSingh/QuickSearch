/**
 * One module-level stack shared by every dismissable layer, so Escape and
 * outside clicks only ever close the topmost one: a popover inside a dialog
 * closes the popover, and a second Escape closes the dialog.
 */
export type DismissReason = "escape" | "outside";

interface Layer {
  contains(target: Node): boolean;
  dismiss(reason: DismissReason): void;
}

const stack: Layer[] = [];
let listening = false;

function onKeyDown(event: KeyboardEvent) {
  if (event.key !== "Escape" || stack.length === 0) return;
  event.preventDefault();
  event.stopPropagation();
  stack[stack.length - 1].dismiss("escape");
}

function onPointerDown(event: PointerEvent) {
  const top = stack[stack.length - 1];
  if (!top) return;
  const target = event.target as Node | null;
  if (target && !top.contains(target)) top.dismiss("outside");
}

export function pushLayer(layer: Layer): () => void {
  stack.push(layer);
  if (!listening) {
    document.addEventListener("keydown", onKeyDown, true);
    document.addEventListener("pointerdown", onPointerDown, true);
    listening = true;
  }
  return () => {
    const i = stack.indexOf(layer);
    if (i >= 0) stack.splice(i, 1);
    if (stack.length === 0 && listening) {
      document.removeEventListener("keydown", onKeyDown, true);
      document.removeEventListener("pointerdown", onPointerDown, true);
      listening = false;
    }
  };
}

export function layerCount(): number {
  return stack.length;
}
