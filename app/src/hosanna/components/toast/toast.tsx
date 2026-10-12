"use client";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { usePresence } from "../../primitives";

export type ToastTone = "neutral" | "success" | "warning" | "danger";

export interface ToastOptions {
  title: string;
  description?: string;
  tone?: ToastTone;
  action?: { label: string; onAction: () => void };
  /** Milliseconds before it goes away on its own. */
  duration?: number;
}

interface ToastItem extends ToastOptions {
  id: number;
  open: boolean;
}

const ToastContext = createContext<(t: ToastOptions) => void>(() => {});

export function useToast() {
  return useContext(ToastContext);
}

/**
 * Holds the two live regions, which are in the tree from the start so new
 * messages are actually announced. Danger and warning go to role="alert";
 * everything else to role="status", which waits for a pause.
 */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([]);
  const nextId = useRef(1);

  const show = useCallback((t: ToastOptions) => {
    const id = nextId.current++;
    setItems((list) => [...list.slice(-2), { ...t, id, open: true }]);
  }, []);
  const close = useCallback((id: number) => {
    setItems((list) => list.map((t) => (t.id === id ? { ...t, open: false } : t)));
  }, []);
  const remove = useCallback((id: number) => {
    setItems((list) => list.filter((t) => t.id !== id));
  }, []);

  const urgent = items.filter((t) => t.tone === "danger" || t.tone === "warning");
  const polite = items.filter((t) => !(t.tone === "danger" || t.tone === "warning"));
  const value = useMemo(() => show, [show]);

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className="hos-toast-region">
        <ol role="status" aria-live="polite" className="hos-toast-region__list">
          {polite.map((t) => (
            <Toast key={t.id} item={t} onClose={close} onGone={remove} />
          ))}
        </ol>
        <ol role="alert" aria-live="assertive" className="hos-toast-region__list">
          {urgent.map((t) => (
            <Toast key={t.id} item={t} onClose={close} onGone={remove} />
          ))}
        </ol>
      </div>
    </ToastContext.Provider>
  );
}

function Toast({ item, onClose, onGone }: { item: ToastItem; onClose: (id: number) => void; onGone: (id: number) => void }) {
  const { mounted, state, ref } = usePresence<HTMLLIElement>(item.open);
  const timer = useRef<number | undefined>(undefined);
  const paused = useRef(false);
  const duration = item.duration ?? (item.action ? 6000 : 3500);

  const arm = useCallback(() => {
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => {
      if (!paused.current) onClose(item.id);
    }, duration);
  }, [duration, item.id, onClose]);

  useEffect(() => {
    arm();
    return () => window.clearTimeout(timer.current);
  }, [arm]);

  useEffect(() => {
    if (!mounted) onGone(item.id);
  }, [mounted, item.id, onGone]);

  if (!mounted) return null;
  return (
    <li
      ref={ref}
      className="hos-toast"
      data-state={state}
      data-tone={item.tone ?? "neutral"}
      onPointerEnter={() => (paused.current = true)}
      onPointerLeave={() => {
        paused.current = false;
        arm();
      }}
      onFocus={() => (paused.current = true)}
      onBlur={() => {
        paused.current = false;
        arm();
      }}
    >
      <span className="hos-toast__dot" aria-hidden="true" />
      <div className="hos-toast__text">
        <p className="hos-toast__title">{item.title}</p>
        {item.description && <p className="hos-toast__description">{item.description}</p>}
      </div>
      {item.action && (
        <button
          type="button"
          className="hos-toast__action"
          onClick={() => {
            item.action?.onAction();
            onClose(item.id);
          }}
        >
          {item.action.label}
        </button>
      )}
      <button type="button" className="hos-toast__close" aria-label="Dismiss" onClick={() => onClose(item.id)}>
        <svg viewBox="0 0 16 16" aria-hidden="true">
          <path d="M4.5 4.5l7 7m0-7l-7 7" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
        </svg>
      </button>
    </li>
  );
}
