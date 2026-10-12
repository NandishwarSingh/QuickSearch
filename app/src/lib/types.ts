export type Kind = "folder" | "app" | "document" | "image" | "audio" | "video" | "code" | "archive" | "other";

export interface Hit {
  id: number;
  name: string;
  path: string;
  dir: string;
  kind: Kind;
  size: number;
  modified: number;
  score: number;
  via: "index" | "contains";
}

export interface Suggestion {
  text: string;
  distance: number;
  files: number;
}

export interface SearchResult {
  text: string;
  terms: string[];
  mode: "index" | "recent";
  total: number;
  hits: Hit[];
  suggestions: Suggestion[];
  indexMs: number;
  scanMs: number;
  scanned: boolean;
  scanFound: number;
  keysVisited: number;
  candidates: number;
  cached: boolean;
  totalMs: number;
}

export interface CrawlProgress {
  files: number;
  folders: number;
  denied: number;
  elapsedMs: number;
  perSecond: number;
  current: string;
}

export interface HistoryEntry {
  label: string;
  kind: "rename" | "hide" | "add-folder" | "remove-folder";
}

export interface HistoryState {
  undo: HistoryEntry[];
  redo: HistoryEntry[];
  capacity: number;
}

export interface Status {
  state: "empty" | "loading" | "indexing" | "ready";
  configured: boolean;
  roots: string[];
  hiddenPaths: string[];
  includeHidden: boolean;
  stats: { files: number; keys: number; height: number; nodes: number; minDegree: number; builtAt: number };
  progress: CrawlProgress | null;
  lastCrawlMs: number;
  lastLoadMs: number;
  threads: number;
  home: string;
  history: HistoryState;
}

export interface TreeStep {
  keys: string[];
  chosen: number;
  leaf: boolean;
  found: boolean;
  comparisons: number;
}

export interface Inspection {
  term: string;
  path: TreeStep[];
  comparisons: number;
  prefixKeys: number;
  height: number;
  nodes: number;
  keys: number;
  minDegree: number;
  files: number;
}

export interface Benchmark {
  term: string;
  runs: number;
  files: number;
  keys: number;
  btreeMicros: number;
  linearMicros: number;
  speedup: number | null;
  btreeMatches: number;
  linearMatches: number;
}

export interface ActionResult {
  done?: string;
  undone?: string | null;
  redone?: string | null;
  kind?: string | null;
  history: HistoryState;
}
