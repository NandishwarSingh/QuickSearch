import { motion } from "motion/react";
import { useCallback, useEffect, useId, useMemo, useRef, useState, type KeyboardEvent } from "react";
import { Button, ErrorState, IconButton, Menu, TabList, TabPanel, layerCount, useToast, type MenuEntry } from "./hosanna";
import { DetailsPanel } from "./components/DetailsPanel";
import { Filters, type Modified, type Sort } from "./components/Filters";
import { FoldersPanel } from "./components/FoldersPanel";
import { HistoryPanel } from "./components/HistoryPanel";
import { CopyIcon, HideIcon, OpenIcon, RedoIcon, RenameIcon, RevealIcon, StackIcon, TreeIcon, UndoIcon } from "./components/icons";
import { Onboarding } from "./components/Onboarding";
import { RenameDialog } from "./components/RenameDialog";
import { optionId, Results } from "./components/Results";
import { SearchBar } from "./components/SearchBar";
import { StatusBar } from "./components/StatusBar";
import type { GlyphState } from "./components/StatusGlyph";
import { ThemeToggle } from "./components/ThemeToggle";
import { TreePanel } from "./components/TreePanel";
import { call, copyText, EngineError, getStatus, onEngineEvent, onSummon, openPath, pickFolder, revealPath } from "./lib/engine";
import { tildify } from "./lib/format";
import type { ActionResult, CrawlProgress, HistoryState, Hit, Kind, SearchResult, Status } from "./lib/types";

type PanelTab = "details" | "tree" | "history" | "folders";

const EMPTY_HISTORY: HistoryState = { undo: [], redo: [], capacity: 50 };

function readDensity(): "compact" | "comfortable" | "spacious" {
  const d = document.documentElement.dataset.density;
  return d === "compact" || d === "spacious" ? d : "comfortable";
}

export default function App() {
  const toast = useToast();
  const listId = useId();
  const panelId = useId();
  const inputRef = useRef<HTMLInputElement>(null);

  const [status, setStatus] = useState<Status | null>(null);
  const [fatal, setFatal] = useState<EngineError | null>(null);
  const [history, setHistory] = useState<HistoryState>(EMPTY_HISTORY);

  const [query, setQuery] = useState("");
  const [kinds, setKinds] = useState<Kind[]>([]);
  const [modified, setModified] = useState<Modified>("any");
  const [sort, setSort] = useState<Sort>("relevance");
  const [result, setResult] = useState<SearchResult | null>(null);
  const [searchError, setSearchError] = useState<EngineError | null>(null);
  const [pending, setPending] = useState(false);
  const [indexVersion, setIndexVersion] = useState(0);
  const [activeId, setActiveId] = useState<number | null>(null);

  const [tab, setTab] = useState<PanelTab>("details");
  const [renameTarget, setRenameTarget] = useState<Hit | null>(null);
  const [menu, setMenu] = useState<{ hit: Hit; x: number; y: number; open: boolean } | null>(null);
  const menuAnchor = useMemo(() => ({ x: menu?.x ?? 0, y: menu?.y ?? 0 }), [menu?.x, menu?.y]);
  const [density, setDensity] = useState(readDensity);

  const historyRef = useRef(history);
  historyRef.current = history;
  const seq = useRef(0);
  const lastTypingAt = useRef(0);
  const lastActionAt = useRef(0);

  // ---------- engine status and events ----------

  const refreshStatus = useCallback(async () => {
    try {
      const s = await getStatus();
      setStatus(s);
      setHistory(s.history);
    } catch (e) {
      setFatal(e as EngineError);
    }
  }, []);

  useEffect(() => {
    refreshStatus();
    return onEngineEvent((name, data) => {
      switch (name) {
        case "engine.ready":
          refreshStatus();
          break;
        case "index.started":
          setStatus((s) => s && { ...s, state: "indexing" });
          break;
        case "index.progress":
          setStatus((s) => s && { ...s, state: "indexing", progress: data as CrawlProgress });
          break;
        case "index.ready":
        case "index.finished":
        case "index.cancelled":
          setStatus((s) => (s ? { ...s, ...(data as Partial<Status>) } : s));
          setIndexVersion((v) => v + 1);
          break;
        case "index.failed":
          toast({ title: "Indexing stopped", description: (data as { message?: string })?.message, tone: "danger" });
          refreshStatus();
          break;
        case "engine.stopped":
          setFatal(new EngineError("engine-stopped", "The search engine stopped. Quit and reopen QuickSearch to bring it back."));
          break;
      }
    });
  }, [refreshStatus, toast]);

  useEffect(() => onSummon(() => inputRef.current?.select()), []);

  // ---------- searching ----------

  const runSearch = useCallback(async () => {
    const id = ++seq.current;
    setPending(true);
    try {
      const r = await call<SearchResult>("search", { text: query, kinds, modified, sort, limit: 200 });
      if (id !== seq.current) return;
      setResult(r);
      setSearchError(null);
      setActiveId((prev) => (r.hits.some((h) => h.id === prev) ? prev : (r.hits[0]?.id ?? null)));
    } catch (e) {
      if (id === seq.current) setSearchError(e as EngineError);
    } finally {
      if (id === seq.current) setPending(false);
    }
  }, [query, kinds, modified, sort]);

  const ready = status != null && (status.configured || status.stats.files > 0);

  useEffect(() => {
    if (!ready) return;
    const t = window.setTimeout(runSearch, query ? 25 : 0);
    return () => window.clearTimeout(t);
  }, [ready, runSearch, indexVersion, query]);

  // While a crawl runs, results grow; refresh them a little under once a second.
  useEffect(() => {
    if (status?.state !== "indexing") return;
    const t = window.setInterval(runSearch, 900);
    return () => window.clearInterval(t);
  }, [status?.state, runSearch]);

  const hits = result?.hits ?? [];
  const activeHit = useMemo(() => hits.find((h) => h.id === activeId) ?? null, [hits, activeId]);

  // ---------- actions ----------

  const undo = useCallback(async () => {
    try {
      const r = await call<ActionResult>("history.undo");
      setHistory(r.history);
      lastActionAt.current = Date.now();
      toast({ title: r.undone ? `Undone: ${r.undone}` : "Nothing to undo", tone: "neutral" });
      refreshStatus();
      runSearch();
    } catch (e) {
      toast({ title: "Couldn't undo", description: (e as EngineError).message, tone: "danger" });
    }
  }, [toast, runSearch, refreshStatus]);

  const redo = useCallback(async () => {
    try {
      const r = await call<ActionResult>("history.redo");
      setHistory(r.history);
      lastActionAt.current = Date.now();
      toast({ title: r.redone ? `Redone: ${r.redone}` : "Nothing to redo", tone: "neutral" });
      refreshStatus();
      runSearch();
    } catch (e) {
      toast({ title: "Couldn't redo", description: (e as EngineError).message, tone: "danger" });
    }
  }, [toast, runSearch, refreshStatus]);

  /** Runs an undoable action and offers Undo right in the confirmation. */
  const perform = useCallback(
    async (method: string, params: Record<string, unknown>) => {
      const r = await call<ActionResult>(method, params);
      setHistory(r.history);
      lastActionAt.current = Date.now();
      const depth = r.history.undo.length;
      // The toast's Undo only undoes this action, and only while it is still on top of the stack.
      const undoThis = () => {
        const h = historyRef.current;
        if (h.undo.length === depth && h.undo[0]?.label === r.done) undo();
        else toast({ title: "That was already undone, or something newer is on top", tone: "neutral" });
      };
      toast({ title: r.done ?? "Done", tone: "success", action: { label: "Undo", onAction: undoThis } });
      refreshStatus();
      runSearch();
      return r;
    },
    [toast, undo, runSearch, refreshStatus],
  );

  const open = useCallback(
    (hit: Hit) => openPath(hit.path).catch((e: EngineError) => toast({ title: e.message, tone: "danger" })),
    [toast],
  );
  const reveal = useCallback(
    (hit: Hit) => revealPath(hit.path).catch((e: EngineError) => toast({ title: e.message, tone: "danger" })),
    [toast],
  );
  const copy = useCallback(
    (hit: Hit) =>
      copyText(hit.path)
        .then(() => toast({ title: "Path copied", description: tildify(hit.path, status?.home ?? ""), tone: "neutral" }))
        .catch(() => toast({ title: "Couldn't reach the clipboard", tone: "danger" })),
    [toast, status?.home],
  );
  const hide = useCallback(
    (hit: Hit) => perform("files.hide", { path: hit.path }).catch((e: EngineError) => toast({ title: e.message, tone: "danger" })),
    [perform, toast],
  );
  const rename = useCallback(
    async (hit: Hit, name: string) => {
      await perform("files.rename", { path: hit.path, name });
    },
    [perform],
  );

  const addFolder = useCallback(async () => {
    const path = await pickFolder();
    if (!path) return;
    try {
      await perform("folders.add", { path });
    } catch (e) {
      toast({ title: "Couldn't add that folder", description: (e as EngineError).message, tone: "danger" });
    }
  }, [perform, refreshStatus, toast]);

  const removeFolder = useCallback(
    async (path: string) => {
      try {
        await perform("folders.remove", { path });
      } catch (e) {
        toast({ title: "Couldn't remove that folder", description: (e as EngineError).message, tone: "danger" });
      }
    },
    [perform, refreshStatus, toast],
  );

  const engineCall = useCallback(
    async (method: string, params: Record<string, unknown> = {}) => {
      try {
        setStatus(await call<Status>(method, params));
      } catch (e) {
        toast({ title: (e as EngineError).message, tone: "danger" });
      }
    },
    [toast],
  );

  const changeDensity = (d: "compact" | "comfortable" | "spacious") => {
    setDensity(d);
    document.documentElement.dataset.density = d;
    try {
      localStorage.setItem("qs.density", d);
    } catch {
      // Storage off: the setting lasts for this session only.
    }
  };

  // ---------- keyboard ----------

  const move = (delta: number) => {
    if (hits.length === 0) return;
    const i = hits.findIndex((h) => h.id === activeId);
    const next = Math.max(0, Math.min(hits.length - 1, (i < 0 ? -1 : i) + delta));
    setActiveId(hits[next].id);
  };

  const onSearchKey = (e: KeyboardEvent<HTMLInputElement>) => {
    const mod = e.metaKey || e.ctrlKey;
    if (e.key === "ArrowDown") {
      e.preventDefault();
      move(1);
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      move(-1);
    } else if (e.key === "PageDown") {
      e.preventDefault();
      move(10);
    } else if (e.key === "PageUp") {
      e.preventDefault();
      move(-10);
    } else if (e.key === "Enter" && activeHit) {
      e.preventDefault();
      if (mod) reveal(activeHit);
      else open(activeHit);
    } else if (e.key === "Escape" && query) {
      e.preventDefault();
      setQuery("");
    } else if (!mod && !e.altKey && e.key.length === 1) {
      lastTypingAt.current = Date.now();
    } else if (e.key === "Backspace" || e.key === "Delete") {
      lastTypingAt.current = Date.now();
    }
  };

  useEffect(() => {
    const onKey = (e: globalThis.KeyboardEvent) => {
      if (layerCount() > 0) return;
      const mod = e.metaKey || e.ctrlKey;
      const key = e.key.toLowerCase();
      const inSearch = document.activeElement === inputRef.current;
      const inOtherField = !inSearch && (document.activeElement as HTMLElement | null)?.matches("input, textarea, select");

      if (mod && (key === "k" || key === "f")) {
        e.preventDefault();
        inputRef.current?.focus();
        inputRef.current?.select();
      } else if (mod && key === "z" && !inOtherField) {
        // In the search field, ⌘Z undoes typing unless an app action happened after the last keystroke.
        if (inSearch && lastTypingAt.current > lastActionAt.current) return;
        e.preventDefault();
        if (e.shiftKey) redo();
        else undo();
      } else if (mod && e.shiftKey && activeHit && key === "c") {
        e.preventDefault();
        copy(activeHit);
      } else if (mod && e.shiftKey && activeHit && key === "r") {
        e.preventDefault();
        setRenameTarget(activeHit);
      } else if (mod && e.shiftKey && activeHit && key === "h") {
        e.preventDefault();
        hide(activeHit);
      } else if (mod && ["1", "2", "3", "4"].includes(key)) {
        e.preventDefault();
        setTab((["details", "tree", "history", "folders"] as PanelTab[])[Number(key) - 1]);
      } else if (key === "/" && !inSearch && !inOtherField) {
        e.preventDefault();
        inputRef.current?.focus();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [undo, redo, copy, hide, activeHit]);

  // ---------- render ----------

  if (fatal) {
    return (
      <div className="app app--center">
        <ErrorState
          title="QuickSearch lost its search engine"
          description={fatal.message}
          detail={fatal.ref}
          actions={<Button onClick={() => window.location.reload()}>Try again</Button>}
        />
      </div>
    );
  }

  if (!status) {
    return (
      <div className="app app--center" aria-busy="true">
        <p className="starting">Starting the search engine</p>
      </div>
    );
  }

  if (!status.configured && status.stats.files === 0 && status.state !== "indexing") {
    return (
      <div className="app">
        <div className="toolbar toolbar--bare" data-tauri-drag-region="">
          <span className="toolbar__spacer" data-tauri-drag-region="" />
          <ThemeToggle />
        </div>
        <Onboarding
          status={status}
          pickFolder={pickFolder}
          onStart={async (roots) => {
            await engineCall("index.build", { roots });
          }}
        />
      </div>
    );
  }

  const glyph: GlyphState = status.state === "indexing" || pending ? "busy" : result && result.mode === "index" && result.total === 0 ? "empty" : "idle";
  const filtered = kinds.length > 0 || modified !== "any";

  const menuEntries: MenuEntry[] = menu
    ? [
        { label: "Open", shortcut: "↵", icon: <OpenIcon />, onSelect: () => open(menu.hit) },
        { label: "Show in Finder", shortcut: "⌘↵", icon: <RevealIcon />, onSelect: () => reveal(menu.hit) },
        { label: "Copy path", shortcut: "⌘⇧C", icon: <CopyIcon />, onSelect: () => copy(menu.hit) },
        { kind: "separator" },
        { label: "Rename", shortcut: "⌘⇧R", icon: <RenameIcon />, onSelect: () => setRenameTarget(menu.hit) },
        { label: "Hide from results", shortcut: "⌘⇧H", icon: <HideIcon />, onSelect: () => hide(menu.hit) },
      ]
    : [];

  return (
    <div className="app">
      <header className="toolbar" data-tauri-drag-region="">
        <SearchBar
          ref={inputRef}
          value={query}
          onChange={setQuery}
          onKeyDown={onSearchKey}
          glyph={glyph}
          listId={listId}
          activeOptionId={activeId != null ? optionId(listId, activeId) : undefined}
          expanded={hits.length > 0}
        />
        <div className="toolbar__actions">
          <IconButton label="Undo" shortcut="⌘Z" onClick={undo} disabled={history.undo.length === 0}>
            <UndoIcon />
          </IconButton>
          <IconButton label="Redo" shortcut="⌘⇧Z" onClick={redo} disabled={history.redo.length === 0}>
            <RedoIcon />
          </IconButton>
          <ThemeToggle />
        </div>
      </header>

      <Filters
        kinds={kinds}
        onKindsChange={setKinds}
        modified={modified}
        onModifiedChange={setModified}
        sort={sort}
        onSortChange={setSort}
      />

      <div className="main">
        <Results
          listId={listId}
          result={result}
          error={searchError}
          pending={pending && result != null}
          activeId={activeId}
          home={status.home}
          filtered={filtered}
          onActivate={(h) => setActiveId(h.id)}
          onOpen={open}
          onContextMenu={(hit, x, y) => setMenu({ hit, x, y, open: true })}
          onSuggestion={(t) => setQuery(t)}
          onClearFilters={() => {
            setKinds([]);
            setModified("any");
          }}
          onRetry={runSearch}
        />

        <aside className="panel" aria-label="Details and index">
          <TabList
            label="Panels"
            idBase={panelId}
            value={tab}
            onValueChange={setTab}
            items={[
              { value: "details", label: "Details" },
              { value: "tree", label: <><TreeIcon className="tab-icon" />B-tree</>, textLabel: "B-tree" },
              {
                value: "history",
                label: (
                  <>
                    <StackIcon className="tab-icon" />
                    History
                    {history.undo.length > 0 && <span className="tab-count">{history.undo.length}</span>}
                  </>
                ),
                textLabel: "History",
              },
              { value: "folders", label: "Folders" },
            ]}
          />
          <motion.div key={tab} className="panel__body" initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.12 }}>
            <TabPanel idBase={panelId} value="details" active={tab === "details"}>
              <DetailsPanel
                hit={activeHit}
                result={result}
                home={status.home}
                onOpen={open}
                onReveal={reveal}
                onCopy={copy}
                onRename={setRenameTarget}
                onHide={hide}
              />
            </TabPanel>
            <TabPanel idBase={panelId} value="tree" active={tab === "tree"}>
              <TreePanel query={query} result={result} version={indexVersion} />
            </TabPanel>
            <TabPanel idBase={panelId} value="history" active={tab === "history"}>
              <HistoryPanel history={history} onUndo={undo} onRedo={redo} />
            </TabPanel>
            <TabPanel idBase={panelId} value="folders" active={tab === "folders"}>
              <FoldersPanel
                status={status}
                density={density}
                onDensityChange={changeDensity}
                onAddFolder={addFolder}
                onRemoveFolder={removeFolder}
                onRefresh={() => engineCall("index.refresh")}
                onCancel={() => engineCall("index.cancel")}
                onIncludeHidden={(v) => engineCall("settings.update", { includeHidden: v })}
              />
            </TabPanel>
          </motion.div>
        </aside>
      </div>

      <StatusBar status={status} result={result} />

      <RenameDialog hit={renameTarget} home={status.home} onClose={() => setRenameTarget(null)} onRename={rename} />
      {menu && (
        <Menu
          open={menu.open}
          onOpenChange={(o) => !o && setMenu((m) => m && { ...m, open: false })}
          anchor={menuAnchor}
          label={`Actions for ${menu.hit.name}`}
          entries={menuEntries}
        />
      )}
    </div>
  );
}
