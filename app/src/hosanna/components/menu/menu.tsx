"use client";
import type { ReactNode } from "react";
import { Portal, useAnchorPosition, useDismissable, useFocusTrap, usePresence, useRovingFocus, type Anchor } from "../../primitives";

export type MenuEntry =
  | { kind?: "item"; label: string; shortcut?: string; icon?: ReactNode; tone?: "danger"; disabled?: boolean; onSelect: () => void }
  | { kind: "separator" };

export interface MenuProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  anchor: Anchor;
  label: string;
  entries: MenuEntry[];
}

/** A popup list of actions, opened from a button or at the pointer. Arrow keys, typeahead, Escape. */
export function Menu({ open, onOpenChange, anchor, label, entries }: MenuProps) {
  const { mounted, state, ref } = usePresence<HTMLDivElement>(open);
  useAnchorPosition(anchor, ref, { open: mounted, side: "bottom", align: "start", offset: 4 });
  useFocusTrap(ref, open && mounted);
  useDismissable(ref, { enabled: open && mounted, onDismiss: () => onOpenChange(false), triggerRef: "current" in anchor ? anchor : undefined });
  const { onKeyDown } = useRovingFocus(ref, { orientation: "vertical" });
  if (!mounted) return null;
  const first = entries.findIndex((e) => e.kind !== "separator" && !e.disabled);
  return (
    <Portal>
      <div ref={ref} role="menu" aria-label={label} className="hos-menu" data-state={state} onKeyDown={onKeyDown}>
        {entries.map((entry, i) => {
          if (entry.kind === "separator") return <div key={`sep-${i}`} role="separator" className="hos-menu__separator" />;
          const autofocus = i === first;
          return (
            <button
              key={entry.label}
              type="button"
              role="menuitem"
              className="hos-menu__item"
              data-hos-item=""
              data-hos-autofocus={autofocus ? "" : undefined}
              data-tone={entry.tone}
              data-disabled={entry.disabled || undefined}
              aria-disabled={entry.disabled || undefined}
              tabIndex={autofocus ? 0 : -1}
              onClick={() => {
                if (entry.disabled) return;
                onOpenChange(false);
                entry.onSelect();
              }}
            >
              {entry.icon && <span className="hos-menu__icon" aria-hidden="true">{entry.icon}</span>}
              <span className="hos-menu__label">{entry.label}</span>
              {entry.shortcut && <kbd className="hos-menu__shortcut">{entry.shortcut}</kbd>}
            </button>
          );
        })}
      </div>
    </Portal>
  );
}
