import { motion } from "motion/react";
import { useEffect, useState } from "react";
import { IconButton } from "../hosanna";

type Theme = "dark" | "light";

function readTheme(): Theme {
  const set = document.documentElement.dataset.theme;
  if (set === "light" || set === "dark") return set;
  return window.matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
}

const RAYS = Array.from({ length: 8 }, (_, i) => (i * Math.PI) / 4);

/** Sun and moon are one drawing: a mask circle slides over the disc to bite out the crescent while the rays pull in. */
export function ThemeToggle() {
  const [theme, setTheme] = useState<Theme>(readTheme);

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    try {
      localStorage.setItem("qs.theme", theme);
    } catch {
      // Private window or storage off: the choice just won't stick.
    }
  }, [theme]);

  const dark = theme === "dark";
  const spring = { type: "spring" as const, stiffness: 520, damping: 34 };
  return (
    <IconButton label={dark ? "Switch to light theme" : "Switch to dark theme"} onClick={() => setTheme(dark ? "light" : "dark")}>
      <motion.svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.6} strokeLinecap="round" animate={{ rotate: dark ? -40 : 0 }} transition={spring}>
        <mask id="qs-moon-mask">
          <rect x="0" y="0" width="24" height="24" fill="white" />
          <motion.circle r="6" fill="black" initial={false} animate={{ cx: dark ? 16.5 : 30, cy: dark ? 8 : 0 }} transition={spring} />
        </mask>
        <motion.circle cx="12" cy="12" fill="currentColor" stroke="none" mask="url(#qs-moon-mask)" initial={false} animate={{ r: dark ? 7.5 : 4.2 }} transition={spring} />
        {RAYS.map((a) => (
          <motion.line
            key={a}
            x1={12 + Math.cos(a) * 7}
            y1={12 + Math.sin(a) * 7}
            x2={12 + Math.cos(a) * 9}
            y2={12 + Math.sin(a) * 9}
            initial={false}
            animate={{ opacity: dark ? 0 : 1, scale: dark ? 0.4 : 1 }}
            style={{ originX: "12px", originY: "12px" }}
            transition={spring}
          />
        ))}
      </motion.svg>
    </IconButton>
  );
}
