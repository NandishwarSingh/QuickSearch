import { AnimatePresence, motion } from "motion/react";
import { Button, Kbd } from "../hosanna";
import type { HistoryEntry, HistoryState } from "../lib/types";
import { RedoIcon, UndoIcon } from "./icons";

interface Props {
  history: HistoryState;
  onUndo: () => void;
  onRedo: () => void;
}

/**
 * The two stacks behind undo and redo, drawn as stacks: newest on top.
 * Undo pops the left stack and pushes onto the right one; redo does the
 * opposite; anything new clears the right stack.
 */
export function HistoryPanel({ history, onUndo, onRedo }: Props) {
  return (
    <div className="history">
      <div className="history__buttons">
        <Button onClick={onUndo} disabled={history.undo.length === 0}>
          <UndoIcon width={15} height={15} />
          Undo
          <Kbd>⌘Z</Kbd>
        </Button>
        <Button onClick={onRedo} disabled={history.redo.length === 0}>
          <RedoIcon width={15} height={15} />
          Redo
          <Kbd>⌘⇧Z</Kbd>
        </Button>
      </div>
      <div className="history__stacks">
        <Stack title="Undo stack" entries={history.undo} empty="Renames, hides and folder changes land here." />
        <Stack title="Redo stack" entries={history.redo} empty="Whatever you undo moves here." />
      </div>
      <p className="tree__caption">
        Each stack keeps the last {history.capacity} actions in a circular array; the oldest falls off the bottom.
      </p>
    </div>
  );
}

const verb: Record<HistoryEntry["kind"], string> = {
  rename: "Rename",
  hide: "Hide",
  "add-folder": "Add folder",
  "remove-folder": "Remove folder",
};

function Stack({ title, entries, empty }: { title: string; entries: HistoryEntry[]; empty: string }) {
  return (
    <section className="stack" aria-label={title}>
      <h3 className="section-title">
        {title} <span className="stack__count">{entries.length}</span>
      </h3>
      <ol className="stack__items">
        <AnimatePresence initial={false}>
          {entries.length === 0 ? (
            <motion.li key="empty" className="stack__empty" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.12 }}>
              {empty}
            </motion.li>
          ) : (
            entries.map((e, i) => (
              <motion.li
                key={`${entries.length - i}-${e.label}`}
                layout
                className="stack__item"
                data-top={i === 0 || undefined}
                initial={{ opacity: 0, y: -10 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                transition={{ duration: 0.16, ease: [0.2, 0, 0, 1] }}
              >
                <span className="stack__kind">{verb[e.kind]}</span>
                <span className="stack__label">{e.label}</span>
                {i === 0 && <span className="stack__top">top</span>}
              </motion.li>
            ))
          )}
        </AnimatePresence>
      </ol>
    </section>
  );
}
