import { formatMs, plural } from "../lib/format";
import type { SearchResult, Status } from "../lib/types";

export function StatusBar({ status, result }: { status: Status; result: SearchResult | null }) {
  const s = status.stats;
  return (
    <footer className="status-bar">
      <span className="status-bar__item">
        {status.state === "indexing" && status.progress
          ? `Indexing: ${plural(status.progress.files, "file")} so far`
          : plural(s.files, "file")}
      </span>
      <span className="status-bar__sep" aria-hidden="true" />
      <span className="status-bar__item">
        {plural(s.keys, "word")} in a B-tree of height {s.height}, t = {s.minDegree}
      </span>
      <span className="status-bar__spacer" />
      {result && (
        <span className="status-bar__item status-bar__timing">
          {result.cached ? "From cache in " : "Searched in "}
          {formatMs(result.totalMs)}
        </span>
      )}
    </footer>
  );
}
