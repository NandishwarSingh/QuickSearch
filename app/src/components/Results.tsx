import { motion } from "motion/react";
import { memo, useEffect, useRef, type MouseEvent } from "react";
import { Button, EmptyState, ErrorState, Skeleton } from "../hosanna";
import type { EngineError } from "../lib/engine";
import { formatSize, formatWhen, kindLabel, tildify } from "../lib/format";
import { highlight } from "../lib/highlight";
import type { Hit, SearchResult } from "../lib/types";
import { resultSummary } from "./Filters";
import { KindIcon } from "./icons";

interface Props {
  listId: string;
  result: SearchResult | null;
  error: EngineError | null;
  pending: boolean;
  activeId: number | null;
  home: string;
  filtered: boolean;
  onActivate: (hit: Hit) => void;
  onOpen: (hit: Hit) => void;
  onContextMenu: (hit: Hit, x: number, y: number) => void;
  onSuggestion: (text: string) => void;
  onClearFilters: () => void;
  onRetry: () => void;
}

export const optionId = (listId: string, id: number) => `${listId}-opt-${id}`;

export function Results({ listId, result, error, pending, activeId, home, filtered, onActivate, onOpen, onContextMenu, onSuggestion, onClearFilters, onRetry }: Props) {
  const listRef = useRef<HTMLUListElement>(null);

  // Keep the active row in view as the arrow keys move it.
  useEffect(() => {
    if (activeId == null) return;
    document.getElementById(optionId(listId, activeId))?.scrollIntoView({ block: "nearest" });
  }, [activeId, listId]);

  if (error && !result) {
    return (
      <div className="results results--state">
        <ErrorState title="Search didn't go through" description={error.message} detail={error.ref} actions={<Button onClick={onRetry}>Try again</Button>} />
      </div>
    );
  }

  if (!result) {
    return (
      <div className="results" aria-busy="true">
        <div className="results__header">
          <Skeleton style={{ width: 120, height: 12 }} />
        </div>
        <ul className="results__list" aria-hidden="true">
          {Array.from({ length: 9 }, (_, i) => (
            <li key={i} className="result result--skeleton">
              <Skeleton className="result__tile" />
              <span className="result__text">
                <Skeleton style={{ width: `${40 + ((i * 17) % 35)}%`, height: 12 }} />
                <Skeleton style={{ width: `${25 + ((i * 23) % 30)}%`, height: 10, marginTop: 6 }} />
              </span>
            </li>
          ))}
        </ul>
      </div>
    );
  }

  const terms = result.terms;
  return (
    <div className="results">
      <div className="results__header">
        <h2 className="results__title">{resultSummary(result.total, result.scanFound, result.mode)}</h2>
        {pending && <span className="results__pending">Updating</span>}
      </div>
      {result.hits.length === 0 ? (
        <NoResults result={result} filtered={filtered} onSuggestion={onSuggestion} onClearFilters={onClearFilters} />
      ) : (
        <ul ref={listRef} id={listId} role="listbox" aria-label="Results" className="results__list">
          {result.hits.map((hit, i) => (
            <Row
              key={hit.id}
              hit={hit}
              index={i}
              listId={listId}
              terms={terms}
              home={home}
              active={hit.id === activeId}
              onActivate={onActivate}
              onOpen={onOpen}
              onContextMenu={onContextMenu}
            />
          ))}
        </ul>
      )}
    </div>
  );
}

interface RowProps {
  hit: Hit;
  index: number;
  listId: string;
  terms: string[];
  home: string;
  active: boolean;
  onActivate: (hit: Hit) => void;
  onOpen: (hit: Hit) => void;
  onContextMenu: (hit: Hit, x: number, y: number) => void;
}

const Row = memo(function Row({ hit, index, listId, terms, home, active, onActivate, onOpen, onContextMenu }: RowProps) {
  const spans = highlight(hit.name, terms, hit.via === "contains");
  return (
    <motion.li
      id={optionId(listId, hit.id)}
      role="option"
      aria-selected={active}
      className="result"
      data-active={active || undefined}
      data-kind={hit.kind}
      initial={{ opacity: 0, y: 3 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.14, delay: Math.min(index, 10) * 0.012, ease: [0.2, 0, 0, 1] }}
      onMouseDown={(e: MouseEvent) => {
        // Keep focus in the search field so typing carries on.
        e.preventDefault();
        onActivate(hit);
      }}
      onDoubleClick={() => onOpen(hit)}
      onContextMenu={(e: MouseEvent) => {
        e.preventDefault();
        onActivate(hit);
        onContextMenu(hit, e.clientX, e.clientY);
      }}
    >
      <span className="result__tile" aria-hidden="true">
        <KindIcon kind={hit.kind} />
      </span>
      <span className="result__text">
        <span className="result__name">
          {spans.map((s, i) => (s.hit ? <mark key={i}>{s.text}</mark> : <span key={i}>{s.text}</span>))}
        </span>
        <span className="result__dir">{tildify(hit.dir, home)}</span>
      </span>
      <span className="result__meta">
        <span className="result__size">{hit.kind === "folder" ? kindLabel.folder : hit.kind === "app" ? kindLabel.app : formatSize(hit.size)}</span>
        <span className="result__when">{formatWhen(hit.modified)}</span>
      </span>
    </motion.li>
  );
});

function NoResults({ result, filtered, onSuggestion, onClearFilters }: { result: SearchResult; filtered: boolean; onSuggestion: (t: string) => void; onClearFilters: () => void }) {
  if (result.mode === "recent") {
    return <EmptyState title="Nothing here yet" description="Files show up here as soon as the index has some." />;
  }
  return (
    <EmptyState
      title={`Nothing matches “${result.text}”`}
      description={
        result.suggestions.length > 0
          ? "No file name has that word. Maybe one of these:"
          : filtered
            ? "Some filters are on. Try clearing them."
            : "No file or folder name in the index contains that. It may be in a folder that isn't indexed."
      }
      actions={
        <>
          {result.suggestions.map((s) => (
            <Button key={s.text} size="sm" onClick={() => onSuggestion(s.text)}>
              {s.text}
              <span className="suggestion__count">{s.files}</span>
            </Button>
          ))}
          {filtered && (
            <Button size="sm" variant="ghost" onClick={onClearFilters}>
              Clear filters
            </Button>
          )}
        </>
      }
    />
  );
}
