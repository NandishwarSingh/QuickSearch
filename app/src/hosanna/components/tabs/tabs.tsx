"use client";
import { forwardRef, useRef, type HTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";
import { useRovingFocus } from "../../primitives";

export interface TabItem<T extends string> {
  value: T;
  label: ReactNode;
  /** Plain text for typeahead when the label isn't just text. */
  textLabel?: string;
}

export interface TabListProps<T extends string> {
  label: string;
  idBase: string;
  value: T;
  items: TabItem<T>[];
  onValueChange: (value: T) => void;
  className?: string;
}

/** Tabs that follow focus: arrow keys move between tabs and select them. */
export function TabList<T extends string>({ label, idBase, value, items, onValueChange, className }: TabListProps<T>) {
  const ref = useRef<HTMLDivElement>(null);
  const { onKeyDown } = useRovingFocus(ref, { orientation: "horizontal" });
  return (
    <div
      ref={ref}
      role="tablist"
      aria-label={label}
      className={cx("hos-tabs", className)}
      onKeyDown={(e) => {
        onKeyDown(e);
        const id = (document.activeElement as HTMLElement | null)?.dataset.value as T | undefined;
        if (id && id !== value) onValueChange(id);
      }}
    >
      {items.map((item) => {
        const selected = item.value === value;
        return (
          <button
            key={item.value}
            type="button"
            role="tab"
            id={`${idBase}-tab-${item.value}`}
            aria-controls={`${idBase}-panel-${item.value}`}
            aria-selected={selected}
            tabIndex={selected ? 0 : -1}
            data-hos-item=""
            data-hos-label={item.textLabel}
            data-value={item.value}
            data-state={selected ? "active" : "inactive"}
            className="hos-tabs__tab"
            onClick={() => onValueChange(item.value)}
          >
            {item.label}
          </button>
        );
      })}
    </div>
  );
}

export interface TabPanelProps extends HTMLAttributes<HTMLDivElement> {
  idBase: string;
  value: string;
  active: boolean;
}

export const TabPanel = forwardRef<HTMLDivElement, TabPanelProps>(function TabPanel({ idBase, value, active, className, children, ...rest }, ref) {
  return (
    <div
      ref={ref}
      role="tabpanel"
      id={`${idBase}-panel-${value}`}
      aria-labelledby={`${idBase}-tab-${value}`}
      hidden={!active}
      tabIndex={0}
      className={cx("hos-tabs__panel", className)}
      {...rest}
    >
      {active && children}
    </div>
  );
});
