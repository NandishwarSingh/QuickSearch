import { Select, ToggleChip } from "../hosanna";
import { formatCount } from "../lib/format";
import type { Kind } from "../lib/types";
import { KindIcon } from "./icons";

export type Modified = "any" | "day" | "week" | "month" | "year";
export type Sort = "relevance" | "name" | "modified" | "size";

const KINDS: { kind: Kind; label: string }[] = [
  { kind: "folder", label: "Folders" },
  { kind: "document", label: "Documents" },
  { kind: "image", label: "Images" },
  { kind: "code", label: "Code" },
  { kind: "audio", label: "Audio" },
  { kind: "video", label: "Video" },
  { kind: "archive", label: "Archives" },
  { kind: "app", label: "Apps" },
];

interface Props {
  kinds: Kind[];
  onKindsChange: (kinds: Kind[]) => void;
  modified: Modified;
  onModifiedChange: (m: Modified) => void;
  sort: Sort;
  onSortChange: (s: Sort) => void;
}

export function Filters({ kinds, onKindsChange, modified, onModifiedChange, sort, onSortChange }: Props) {
  return (
    <div className="filters" role="toolbar" aria-label="Filters">
      <div className="filters__kinds" role="group" aria-label="Kind">
        {KINDS.map(({ kind, label }) => (
          <ToggleChip
            key={kind}
            label={label}
            icon={<KindIcon kind={kind} />}
            checked={kinds.includes(kind)}
            onChange={(e) => onKindsChange(e.target.checked ? [...kinds, kind] : kinds.filter((k) => k !== kind))}
          />
        ))}
      </div>
      <div className="filters__right">
        <Select prefix="Modified" aria-label="Modified" value={modified} onChange={(e) => onModifiedChange(e.target.value as Modified)}>
          <option value="any">Any time</option>
          <option value="day">Today</option>
          <option value="week">This week</option>
          <option value="month">This month</option>
          <option value="year">This year</option>
        </Select>
        <Select prefix="Sort" aria-label="Sort by" value={sort} onChange={(e) => onSortChange(e.target.value as Sort)}>
          <option value="relevance">Best match</option>
          <option value="name">Name</option>
          <option value="modified">Last modified</option>
          <option value="size">Size</option>
        </Select>
      </div>
    </div>
  );
}

export function resultSummary(total: number, scanFound: number, mode: "index" | "recent"): string {
  if (mode === "recent") return "Recently changed";
  const base = total === 1 ? "1 match" : `${formatCount(total)} matches`;
  return scanFound > 0 ? `${base}, ${formatCount(scanFound)} from inside names` : base;
}
