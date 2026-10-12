"use client";
import { forwardRef, useId, type HTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";

export interface SegmentedOption<T extends string> {
  value: T;
  label: ReactNode;
}

export interface SegmentedProps<T extends string> extends Omit<HTMLAttributes<HTMLDivElement>, "onChange"> {
  label: string;
  value: T;
  options: SegmentedOption<T>[];
  onValueChange: (value: T) => void;
}

/** A radio group drawn as joined buttons. Real radios, so arrow keys and forms work natively. */
function SegmentedInner<T extends string>(
  { label, value, options, onValueChange, className, ...rest }: SegmentedProps<T>,
  ref: React.ForwardedRef<HTMLDivElement>,
) {
  const name = useId();
  return (
    <div ref={ref} role="radiogroup" aria-label={label} className={cx("hos-segmented", className)} {...rest}>
      {options.map((o) => (
        <label key={o.value} className="hos-segmented__item" data-state={o.value === value ? "on" : "off"}>
          <input
            type="radio"
            className="hos-segmented__input"
            name={name}
            value={o.value}
            checked={o.value === value}
            onChange={() => onValueChange(o.value)}
          />
          <span className="hos-segmented__label">{o.label}</span>
        </label>
      ))}
    </div>
  );
}

export const Segmented = forwardRef(SegmentedInner) as <T extends string>(
  props: SegmentedProps<T> & { ref?: React.Ref<HTMLDivElement> },
) => ReturnType<typeof SegmentedInner>;
