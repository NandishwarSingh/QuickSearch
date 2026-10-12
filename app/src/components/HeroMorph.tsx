import { animate, motion, useMotionValue, useTransform, type AnimationPlaybackControls } from "motion/react";
import { interpolate } from "flubber";
import { useEffect, useMemo, useRef, useState } from "react";

/**
 * The first-run illustration: a folder becomes a document becomes a
 * magnifier, which is what QuickSearch does (crawl folders, file every name
 * by its words, find them). Flubber builds an interpolator between each pair
 * of outlines so shapes with different point counts still morph smoothly.
 */
const STAGES = [
  { label: "Crawl your folders", d: "M14 32Q14 26 20 26H47L55 34H100Q106 34 106 40V92Q106 98 100 98H20Q14 98 14 92Z" },
  { label: "Split every name into words", d: "M33 12H72L92 32V102Q92 108 86 108H33Q27 108 27 102V18Q27 12 33 12Z" },
  { label: "Find any file as you type", d: "M77 68.6L104.2 95.8L95.8 104.2L68.6 77A30 30 0 1 1 77 68.6Z" },
];

export function HeroMorph({ size = 132 }: { size?: number }) {
  const [stage, setStage] = useState(0);
  const stageRef = useRef(0);
  const progress = useMotionValue(0);
  const reduced = useMemo(() => window.matchMedia("(prefers-reduced-motion: reduce)").matches, []);

  const lerps = useMemo(
    () => STAGES.map((s, i) => interpolate(s.d, STAGES[(i + 1) % STAGES.length].d, { maxSegmentLength: 3 })),
    [],
  );
  const d = useTransform(progress, (t) => lerps[stageRef.current](t));

  useEffect(() => {
    if (reduced) return;
    let controls: AnimationPlaybackControls | undefined;
    const hold = window.setTimeout(() => {
      controls = animate(progress, 1, {
        duration: 0.45,
        ease: [0.2, 0, 0, 1],
        onComplete: () => {
          const next = (stageRef.current + 1) % STAGES.length;
          stageRef.current = next;
          progress.set(0);
          setStage(next);
        },
      });
    }, 1700);
    return () => {
      window.clearTimeout(hold);
      controls?.stop();
    };
  }, [stage, progress, reduced]);

  return (
    <div className="hero-morph">
      <svg width={size} height={size} viewBox="0 0 120 120" aria-hidden="true">
        <motion.path d={d} className="hero-morph__shape" />
      </svg>
      <p className="hero-morph__caption">
        <span className="hero-morph__step">{stage + 1}/3</span> {STAGES[stage].label}
      </p>
    </div>
  );
}
