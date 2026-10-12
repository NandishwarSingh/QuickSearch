"use client";
import { forwardRef, useId, useImperativeHandle, type HTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";
import { Portal, useDismissable, useFocusTrap, usePresence } from "../../primitives";

export interface DialogProps extends Omit<HTMLAttributes<HTMLDivElement>, "title"> {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: ReactNode;
  description?: ReactNode;
  footer?: ReactNode;
  size?: "sm" | "md";
}

/** A modal layer: focus moves in and is trapped, Escape or a click on the scrim closes it, focus goes back after. */
export const Dialog = forwardRef<HTMLDivElement, DialogProps>(function Dialog(
  { open, onOpenChange, title, description, footer, size = "sm", className, children, ...rest },
  forwardedRef,
) {
  const { mounted, state, ref } = usePresence<HTMLDivElement>(open);
  useImperativeHandle(forwardedRef, () => ref.current as HTMLDivElement, [ref]);
  const titleId = useId();
  const descId = useId();
  useFocusTrap(ref, open && mounted);
  useDismissable(ref, { enabled: open && mounted, onDismiss: () => onOpenChange(false) });
  if (!mounted) return null;
  return (
    <Portal>
      <div className="hos-dialog" data-state={state}>
        <div className="hos-dialog__scrim" data-state={state} aria-hidden="true" />
        <div
          ref={ref}
          role="dialog"
          aria-modal="true"
          aria-labelledby={titleId}
          aria-describedby={description ? descId : undefined}
          className={cx("hos-dialog__panel", className)}
          data-state={state}
          data-size={size}
          {...rest}
        >
          <h2 id={titleId} className="hos-dialog__title">
            {title}
          </h2>
          {description && (
            <p id={descId} className="hos-dialog__description">
              {description}
            </p>
          )}
          <div className="hos-dialog__body">{children}</div>
          {footer && <div className="hos-dialog__footer">{footer}</div>}
        </div>
      </div>
    </Portal>
  );
});
