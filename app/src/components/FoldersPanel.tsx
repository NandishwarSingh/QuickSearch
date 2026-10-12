import { Badge, Button, IconButton, Progress, Segmented, Switch } from "../hosanna";
import { formatCount, formatMs, formatWhen, tildify } from "../lib/format";
import type { Status } from "../lib/types";
import { FolderPlusIcon, MinusIcon, RefreshIcon, StopIcon } from "./icons";

interface Props {
  status: Status;
  density: string;
  onDensityChange: (d: "compact" | "comfortable" | "spacious") => void;
  onAddFolder: () => void;
  onRemoveFolder: (path: string) => void;
  onRefresh: () => void;
  onCancel: () => void;
  onIncludeHidden: (v: boolean) => void;
}

export function FoldersPanel({ status, density, onDensityChange, onAddFolder, onRemoveFolder, onRefresh, onCancel, onIncludeHidden }: Props) {
  const indexing = status.state === "indexing";
  const p = status.progress;
  return (
    <div className="folders">
      <section className="tree__section" aria-labelledby="folders-status">
        <div className="section-head">
          <h3 id="folders-status" className="section-title">Index</h3>
          {indexing ? <Badge tone="accent">Indexing</Badge> : <Badge tone="success">Up to date</Badge>}
        </div>
        {indexing && p ? (
          <div className="crawl">
            <Progress label="Indexing" valueText={`${formatCount(p.files)} files so far`} />
            <dl className="pipeline">
              <div><dt>Files found</dt><dd>{formatCount(p.files)}</dd></div>
              <div><dt>Folders listed</dt><dd>{formatCount(p.folders)}</dd></div>
              <div><dt>Speed</dt><dd>{formatCount(p.perSecond)} files/s</dd></div>
              <div><dt>Crawler threads</dt><dd>{status.threads}</dd></div>
              {p.denied > 0 && (
                <div><dt>Not allowed to read</dt><dd>{formatCount(p.denied)}</dd></div>
              )}
            </dl>
            <p className="crawl__current" title={p.current}>{tildify(p.current, status.home)}</p>
            <Button size="sm" variant="ghost" onClick={onCancel}>
              <StopIcon width={14} height={14} />
              Stop
            </Button>
          </div>
        ) : (
          <>
            <dl className="pipeline">
              <div><dt>Files</dt><dd>{formatCount(status.stats.files)}</dd></div>
              <div><dt>Last full crawl</dt><dd>{status.lastCrawlMs ? formatMs(status.lastCrawlMs) : "Loaded from disk"}</dd></div>
              <div><dt>Built</dt><dd>{status.stats.builtAt ? formatWhen(status.stats.builtAt) : "Not yet"}</dd></div>
              <div><dt>Crawler threads</dt><dd>{status.threads}</dd></div>
            </dl>
            <Button size="sm" onClick={onRefresh}>
              <RefreshIcon width={14} height={14} />
              Refresh now
            </Button>
          </>
        )}
      </section>

      <section className="tree__section" aria-labelledby="folders-list">
        <div className="section-head">
          <h3 id="folders-list" className="section-title">Folders</h3>
          <Button size="sm" onClick={onAddFolder}>
            <FolderPlusIcon width={14} height={14} />
            Add folder
          </Button>
        </div>
        {status.roots.length === 0 ? (
          <p className="tree__caption">No folders yet. Add one to start.</p>
        ) : (
          <ul className="roots">
            {status.roots.map((r) => (
              <li key={r} className="roots__item">
                <span className="roots__path" title={r}>{r === status.home ? `Home folder (${r})` : tildify(r, status.home)}</span>
                <IconButton label={`Remove ${tildify(r, status.home)} from the index`} size="sm" onClick={() => onRemoveFolder(r)} tooltipSide="left">
                  <MinusIcon />
                </IconButton>
              </li>
            ))}
          </ul>
        )}
        {status.hiddenPaths.length > 0 && (
          <p className="tree__caption">
            {status.hiddenPaths.length} item{status.hiddenPaths.length === 1 ? " is" : "s are"} hidden from results.
          </p>
        )}
      </section>

      <section className="tree__section" aria-labelledby="folders-options">
        <h3 id="folders-options" className="section-title">Options</h3>
        <Switch
          label="Include hidden files"
          description="Names that start with a dot. Takes effect on the next refresh."
          checked={status.includeHidden}
          onChange={(e) => onIncludeHidden(e.target.checked)}
        />
        <div className="option-row">
          <span className="option-row__label">Row density</span>
          <Segmented
            label="Row density"
            value={density as "compact" | "comfortable" | "spacious"}
            onValueChange={onDensityChange}
            options={[
              { value: "compact", label: "Compact" },
              { value: "comfortable", label: "Comfortable" },
              { value: "spacious", label: "Spacious" },
            ]}
          />
        </div>
      </section>
    </div>
  );
}
