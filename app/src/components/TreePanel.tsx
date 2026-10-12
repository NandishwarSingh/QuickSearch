import { AnimatePresence, motion } from "motion/react";
import { useEffect, useState } from "react";
import { Button, Skeleton } from "../hosanna";
import { call, type EngineError } from "../lib/engine";
import { formatCount, formatMicros, formatMs } from "../lib/format";
import type { Benchmark, Inspection, SearchResult } from "../lib/types";

/** How many keys of a node to show around the one the lookup picked. */
const WINDOW = 3;

interface Props {
  query: string;
  result: SearchResult | null;
  version: number;
}

/**
 * Shows the B-tree lookup for the first word typed: the nodes it passes on
 * the way down, the key it picked in each, and the comparisons it made.
 * Also runs the measured comparison against a plain scan.
 */
export function TreePanel({ query, result, version }: Props) {
  const [inspection, setInspection] = useState<Inspection | null>(null);
  const [bench, setBench] = useState<Benchmark | null>(null);
  const [benchError, setBenchError] = useState<EngineError | null>(null);
  const [running, setRunning] = useState(false);

  useEffect(() => {
    let live = true;
    const t = window.setTimeout(() => {
      call<Inspection>("tree.inspect", { text: query })
        .then((r) => live && setInspection(r))
        .catch(() => live && setInspection(null));
    }, 120);
    return () => {
      live = false;
      window.clearTimeout(t);
    };
  }, [query, version]);

  useEffect(() => setBench(null), [inspection?.term]);

  const runBench = async () => {
    setRunning(true);
    setBenchError(null);
    try {
      setBench(await call<Benchmark>("benchmark.run", { text: inspection?.term || "a", runs: 15 }));
    } catch (e) {
      setBenchError(e as EngineError);
    } finally {
      setRunning(false);
    }
  };

  if (!inspection) {
    return (
      <div className="tree" aria-busy="true">
        <Skeleton style={{ height: 64 }} />
        <Skeleton style={{ height: 120, marginTop: 16 }} />
      </div>
    );
  }

  const maxKeys = 2 * inspection.minDegree - 1;
  return (
    <div className="tree">
      <section className="tree__section" aria-labelledby="tree-path">
        <h3 id="tree-path" className="section-title">
          {inspection.term ? (
            <>
              Looking up <span className="tree__term">{inspection.term}</span>
            </>
          ) : (
            "Lookup path"
          )}
        </h3>
        {!inspection.term ? (
          <p className="tree__caption">Type a word to watch the lookup walk from the root to a leaf.</p>
        ) : (
          <>
            <ol className="tree__path">
              <AnimatePresence initial={false} mode="popLayout">
                {inspection.path.map((step, level) => (
                  <motion.li
                    key={`${inspection.term}-${level}`}
                    className="tree__level"
                    initial={{ opacity: 0, y: -6 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 0.16, delay: level * 0.11, ease: [0.2, 0, 0, 1] }}
                  >
                    <div className="tree__level-head">
                      <span>{level === 0 ? "Root" : step.leaf ? "Leaf" : `Level ${level + 1}`}</span>
                      <span className="tree__cmp">
                        {step.comparisons} comparison{step.comparisons === 1 ? "" : "s"} of {step.keys.length} keys
                      </span>
                    </div>
                    <NodeView step={step} />
                  </motion.li>
                ))}
              </AnimatePresence>
            </ol>
            <p className="tree__caption">
              {inspection.comparisons} comparisons in total. The prefix <span className="tree__term">{inspection.term}</span> matches{" "}
              {formatCount(inspection.prefixKeys)} key{inspection.prefixKeys === 1 ? "" : "s"}, read in order from that point.
            </p>
          </>
        )}
      </section>

      <section className="tree__section" aria-labelledby="tree-bench">
        <div className="section-head">
          <h3 id="tree-bench" className="section-title">B-tree against a full scan</h3>
          <Button size="sm" onClick={runBench} loading={running}>
            {bench ? "Run again" : "Measure"}
          </Button>
        </div>
        <p className="tree__caption">
          Finds every file with a word starting “{inspection.term || "a"}” both ways on your real index, {bench?.runs ?? 15} runs each, and
          shows the median.
        </p>
        {benchError && <p className="tree__error">{benchError.message}</p>}
        {bench && <BenchBars bench={bench} />}
      </section>
      {result && result.mode === "index" && (
        <section className="tree__section" aria-labelledby="tree-query">
          <h3 id="tree-query" className="section-title">This search</h3>
          <dl className="pipeline">
            <div><dt>Keys read</dt><dd>{formatCount(result.keysVisited)}</dd></div>
            <div><dt>Candidates after merge</dt><dd>{formatCount(result.candidates)}</dd></div>
            <div><dt>Index time</dt><dd>{formatMs(result.indexMs)}</dd></div>
            <div><dt>Name scan</dt><dd>{result.scanned ? formatMs(result.scanMs) : "Not needed"}</dd></div>
            <div><dt>Answered from cache</dt><dd>{result.cached ? "Yes" : "No"}</dd></div>
          </dl>
        </section>
      )}

      <section className="tree__section" aria-labelledby="tree-shape">
        <h3 id="tree-shape" className="section-title">The index</h3>
        <dl className="tree__stats">
          <div><dt>Words</dt><dd>{formatCount(inspection.keys)}</dd></div>
          <div><dt>Height</dt><dd>{inspection.height}</dd></div>
          <div><dt>Nodes</dt><dd>{formatCount(inspection.nodes)}</dd></div>
          <div><dt>Keys per node</dt><dd>{inspection.minDegree - 1} to {maxKeys}</dd></div>
        </dl>
        <p className="tree__caption">
          A B-tree of minimum degree t = {inspection.minDegree}. Every word from every file name is a key, and each key holds the
          sorted ids of the files that contain it.
        </p>
      </section>

    </div>
  );
}

function NodeView({ step }: { step: Inspection["path"][number] }) {
  const from = Math.max(0, step.chosen - WINDOW);
  const to = Math.min(step.keys.length, step.chosen + WINDOW + 1);
  const shown = step.keys.slice(from, to);
  return (
    <div className="node" role="img" aria-label={`Node with ${step.keys.length} keys`}>
      {from > 0 && <span className="node__more">+{from}</span>}
      {shown.map((k, i) => {
        const idx = from + i;
        const isGap = !step.found && idx === step.chosen;
        return (
          <span key={idx} className="node__slot">
            {isGap && <span className="node__gap" title="Goes down here" />}
            <span className="node__key" data-found={step.found && idx === step.chosen ? "" : undefined}>
              {k}
            </span>
          </span>
        );
      })}
      {!step.found && step.chosen >= step.keys.length && <span className="node__gap" />}
      {to < step.keys.length && <span className="node__more">+{step.keys.length - to}</span>}
    </div>
  );
}

function BenchBars({ bench }: { bench: Benchmark }) {
  const max = Math.max(bench.btreeMicros, bench.linearMicros, 1);
  const rows = [
    { label: "B-tree prefix lookup", value: bench.btreeMicros, matches: bench.btreeMatches, tone: "accent" },
    { label: "Scan every name", value: bench.linearMicros, matches: bench.linearMatches, tone: "neutral" },
  ];
  const agree = bench.btreeMatches === bench.linearMatches;
  return (
    <div className="bench">
      {rows.map((r, i) => (
        <div key={r.label} className="bench__row">
          <div className="bench__label">
            <span>{r.label}</span>
            <span className="hos-mono">{formatMicros(r.value)}</span>
          </div>
          <div className="bench__track">
            <motion.div
              className="bench__bar"
              data-tone={r.tone}
              initial={{ scaleX: 0 }}
              animate={{ scaleX: Math.max(r.value / max, 0.004) }}
              transition={{ duration: 0.32, delay: i * 0.06, ease: [0.2, 0, 0, 1] }}
            />
          </div>
          <div className="bench__matches">{formatCount(r.matches)} files</div>
        </div>
      ))}
      <p className="bench__verdict">
        {bench.speedup != null && bench.speedup >= 1
          ? `${bench.speedup}x faster with the index, over ${formatCount(bench.files)} files.`
          : `About the same speed here, over ${formatCount(bench.files)} files.`}{" "}
        {agree ? "Both found the same files." : "The two counts differ, which points to a tokenizer edge case."}
      </p>
    </div>
  );
}
