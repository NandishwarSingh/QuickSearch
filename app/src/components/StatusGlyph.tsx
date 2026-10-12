import { motion } from "motion/react";

/**
 * The search field's icon. One stroked path made of a closed ring (four
 * cubic curves) and an open stroke (two cubic curves). Every state uses the
 * same commands with different points, so Motion can morph the path's "d"
 * attribute directly between them.
 */
export type GlyphState = "idle" | "busy" | "done" | "empty";

type Pt = [number, number];
const f = (n: number) => n.toFixed(2);

function ring(cx: number, cy: number, r: number, k: number) {
  const c = r * k;
  return [
    `M${f(cx)} ${f(cy - r)}`,
    `C${f(cx + c)} ${f(cy - r)} ${f(cx + r)} ${f(cy - c)} ${f(cx + r)} ${f(cy)}`,
    `C${f(cx + r)} ${f(cy + c)} ${f(cx + c)} ${f(cy + r)} ${f(cx)} ${f(cy + r)}`,
    `C${f(cx - c)} ${f(cy + r)} ${f(cx - r)} ${f(cy + c)} ${f(cx - r)} ${f(cy)}`,
    `C${f(cx - r)} ${f(cy - c)} ${f(cx - c)} ${f(cy - r)} ${f(cx)} ${f(cy - r)}Z`,
  ].join("");
}

function stroke(a: Pt, b: Pt, c: Pt) {
  return `M${f(a[0])} ${f(a[1])}C${f(a[0])} ${f(a[1])} ${f(b[0])} ${f(b[1])} ${f(b[0])} ${f(b[1])}C${f(b[0])} ${f(b[1])} ${f(c[0])} ${f(c[1])} ${f(c[0])} ${f(c[1])}`;
}

const CIRCLE_K = 0.5523;
const SQUIRCLE_K = 0.86;

const SHAPES = {
  idle: ring(10.5, 10.5, 6.25, CIRCLE_K) + stroke([15.2, 15.2], [17.6, 17.6], [20, 20]),
  empty: ring(10.5, 10.5, 6.25, CIRCLE_K) + stroke([8, 10.5], [10.5, 10.5], [13, 10.5]),
  done: ring(12, 12, 8, CIRCLE_K) + stroke([8.6, 12.3], [11, 14.6], [15.6, 9.6]),
  busyA: ring(12, 12, 7, SQUIRCLE_K) + stroke([12, 12], [12, 12], [12, 12]),
  busyB: ring(12, 12, 7.6, CIRCLE_K) + stroke([12, 12], [12, 12], [12, 12]),
};

export function StatusGlyph({ state, size = 18 }: { state: GlyphState; size?: number }) {
  const busy = state === "busy";
  return (
    <motion.svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
      style={{ originX: "50%", originY: "50%" }}
      animate={{ rotate: busy ? 360 : 0 }}
      transition={busy ? { duration: 2.4, repeat: Infinity, ease: "linear" } : { duration: 0.18 }}
    >
      <motion.path
        stroke="currentColor"
        strokeWidth={1.8}
        strokeLinecap="round"
        strokeLinejoin="round"
        initial={false}
        animate={{ d: busy ? [SHAPES.busyA, SHAPES.busyB, SHAPES.busyA] : SHAPES[state] }}
        transition={busy ? { duration: 1.4, repeat: Infinity, ease: "easeInOut" } : { duration: 0.18, ease: [0.2, 0, 0, 1] }}
      />
    </motion.svg>
  );
}
