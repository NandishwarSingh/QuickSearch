import { Badge, Button, EmptyState, Kbd } from "../hosanna";
import { formatFullDate, formatSize, kindLabel, tildify } from "../lib/format";
import type { Hit, SearchResult } from "../lib/types";
import { CopyIcon, HideIcon, KindIcon, OpenIcon, RenameIcon, RevealIcon } from "./icons";

interface Props {
  hit: Hit | null;
  result: SearchResult | null;
  home: string;
  onOpen: (hit: Hit) => void;
  onReveal: (hit: Hit) => void;
  onCopy: (hit: Hit) => void;
  onRename: (hit: Hit) => void;
  onHide: (hit: Hit) => void;
}

export function DetailsPanel({ hit, result, home, onOpen, onReveal, onCopy, onRename, onHide }: Props) {
  if (!hit) {
    return (
      <EmptyState
        className="panel-empty"
        title="Nothing selected"
        description="Pick a result to see where it lives and what you can do with it. The arrow keys move through the list."
      />
    );
  }
  const terms = result?.terms ?? [];
  return (
    <div className="details">
      <div className="details__head">
        <span className="details__tile" aria-hidden="true">
          <KindIcon kind={hit.kind} />
        </span>
        <div className="details__title">
          <h2 className="details__name">{hit.name}</h2>
          <p className="details__kind">{kindLabel[hit.kind]}</p>
        </div>
      </div>

      <div className="details__actions">
        <Button variant="primary" onClick={() => onOpen(hit)}>
          <OpenIcon width={15} height={15} />
          Open
          <Kbd className="details__kbd">↵</Kbd>
        </Button>
        <Button onClick={() => onReveal(hit)}>
          <RevealIcon width={15} height={15} />
          Show in Finder
        </Button>
      </div>

      <dl className="facts">
        <dt>Where</dt>
        <dd className="facts__path">{tildify(hit.dir, home)}</dd>
        {hit.kind !== "folder" && hit.kind !== "app" && (
          <>
            <dt>Size</dt>
            <dd>{formatSize(hit.size)}</dd>
          </>
        )}
        <dt>Modified</dt>
        <dd>{formatFullDate(hit.modified)}</dd>
        <dt>Matched</dt>
        <dd>
          {result?.mode === "recent" ? (
            <Badge>Recent file</Badge>
          ) : hit.via === "index" ? (
            <Badge tone="accent">B-tree word match</Badge>
          ) : (
            <Badge tone="warning">Found by scanning names</Badge>
          )}
        </dd>
        {terms.length > 0 && (
          <>
            <dt>Score</dt>
            <dd className="hos-mono">{hit.score}</dd>
          </>
        )}
      </dl>

      <div className="details__more" role="group" aria-label="More actions">
        <button type="button" className="action-row" onClick={() => onCopy(hit)}>
          <CopyIcon />
          <span>Copy path</span>
          <Kbd>⌘⇧C</Kbd>
        </button>
        <button type="button" className="action-row" onClick={() => onRename(hit)}>
          <RenameIcon />
          <span>Rename</span>
          <Kbd>⌘⇧R</Kbd>
        </button>
        <button type="button" className="action-row" onClick={() => onHide(hit)}>
          <HideIcon />
          <span>Hide from results</span>
          <Kbd>⌘⇧H</Kbd>
        </button>
      </div>
      <p className="details__note">Rename and hide can both be undone with ⌘Z.</p>
    </div>
  );
}
