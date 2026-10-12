"use client";
import { forwardRef, type HTMLAttributes, type ReactNode } from "react";
import { cx } from "../../cx";

export interface EmptyStateProps extends Omit<HTMLAttributes<HTMLDivElement>, "title"> {
  art?: ReactNode;
  title: ReactNode;
  description?: ReactNode;
  actions?: ReactNode;
}

export const EmptyState = forwardRef<HTMLDivElement, EmptyStateProps>(function EmptyState({ art, title, description, actions, className, children, ...rest }, ref) {
  return (
    <div ref={ref} className={cx("hos-empty-state", className)} {...rest}>
      {art && <div className="hos-empty-state__art">{art}</div>}
      <h2 className="hos-empty-state__title">{title}</h2>
      {description && <p className="hos-empty-state__description">{description}</p>}
      {children}
      {actions && <div className="hos-empty-state__actions">{actions}</div>}
    </div>
  );
});

export interface ErrorStateProps extends Omit<HTMLAttributes<HTMLDivElement>, "title"> {
  title: ReactNode;
  description?: ReactNode;
  /** A traceable reference for support, never raw exception text. */
  detail?: string;
  actions?: ReactNode;
}

export const ErrorState = forwardRef<HTMLDivElement, ErrorStateProps>(function ErrorState({ title, description, detail, actions, className, ...rest }, ref) {
  return (
    <div ref={ref} role="alert" className={cx("hos-error-state", className)} {...rest}>
      <span className="hos-error-state__dot" aria-hidden="true" />
      <h2 className="hos-error-state__title">{title}</h2>
      {description && <p className="hos-error-state__description">{description}</p>}
      {detail && <p className="hos-error-state__detail">Reference {detail}</p>}
      {actions && <div className="hos-empty-state__actions">{actions}</div>}
    </div>
  );
});
