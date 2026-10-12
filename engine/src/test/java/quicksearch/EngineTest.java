package quicksearch;

import static quicksearch.TestRunner.check;
import static quicksearch.TestRunner.equal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import quicksearch.history.FolderCommand;
import quicksearch.history.HideCommand;
import quicksearch.history.History;
import quicksearch.history.RenameCommand;
import quicksearch.index.Index;
import quicksearch.index.IndexStore;
import quicksearch.index.Indexer;
import quicksearch.index.Settings;
import quicksearch.json.Json;
import quicksearch.search.Query;
import quicksearch.search.SearchEngine;

/** End to end: crawl a temporary folder tree, search it, and undo and redo real changes. */
public final class EngineTest {

    private record Fixture(Path home, Path data, Indexer indexer, SearchEngine search) {}

    private static Fixture fixture() throws Exception {
        Path home = Files.createTempDirectory("qs-home");
        Path data = Files.createTempDirectory("qs-data");
        write(home, "Documents/QuarterlyReport_2024.pdf");
        write(home, "Documents/Budget 2024.xlsx");
        write(home, "Documents/notes/meeting-notes.md");
        write(home, "Projects/quicksearch/src/BTree.java");
        write(home, "Projects/quicksearch/node_modules/left-pad/index.js");
        write(home, "Projects/quicksearch/.git/config");
        write(home, "Pictures/holiday-beach.jpg");
        write(home, "Music/report-on-jazz.mp3");
        write(home, "Desktop/portfolio.key");
        Settings settings = Settings.defaults(home.toString());
        settings.roots.clear();
        Indexer indexer = new Indexer(data, settings, (name, payload) -> {});
        indexer.start();
        SearchEngine search = new SearchEngine(indexer, 2);
        indexer.build(List.of(home.toString()));
        waitUntilReady(indexer);
        return new Fixture(home, data, indexer, search);
    }

    private static void write(Path root, String rel) throws IOException {
        Path p = root.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, rel);
    }

    private static void waitUntilReady(Indexer indexer) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        Thread.sleep(50);
        while (indexer.state() != Indexer.State.READY) {
            if (System.nanoTime() > deadline) throw new AssertionError("index never became ready");
            Thread.sleep(20);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> names(SearchEngine s, String text) {
        Map<String, Object> r = s.search(Query.from(Json.obj("text", text)));
        List<String> out = new ArrayList<>();
        for (Map<String, Object> h : (List<Map<String, Object>>) r.get("hits")) out.add((String) h.get("name"));
        return out;
    }

    public static void testCrawlSkipsNoiseAndFindsByWordPrefix() throws Exception {
        Fixture f = fixture();
        try {
            check(names(f.search(), "quarterly").contains("QuarterlyReport_2024.pdf"), "whole-word prefix");
            check(names(f.search(), "rep").contains("QuarterlyReport_2024.pdf"), "camelCase word prefix");
            check(names(f.search(), "rep").contains("report-on-jazz.mp3"), "dash-separated word prefix");
            equal(List.of("Budget 2024.xlsx"), names(f.search(), "budget 2024"), "two words are ANDed");
            check(names(f.search(), "left").isEmpty(), "node_modules is skipped");
            check(names(f.search(), "config").isEmpty(), "hidden folders are skipped");
        } finally {
            cleanup(f);
        }
    }

    @SuppressWarnings("unchecked")
    public static void testSubstringFallbackAndSuggestions() throws Exception {
        Fixture f = fixture();
        try {
            Map<String, Object> r = f.search().search(Query.from(Json.obj("text", "folio")));
            List<Map<String, Object>> hits = (List<Map<String, Object>>) r.get("hits");
            equal(1, hits.size(), "one hit for a mid-word match");
            equal("contains", hits.get(0).get("via"), "found by the scan, not the index");

            Map<String, Object> miss = f.search().search(Query.from(Json.obj("text", "hollyday")));
            List<Map<String, Object>> sugg = (List<Map<String, Object>>) miss.get("suggestions");
            check(!sugg.isEmpty() && sugg.get(0).get("text").equals("holiday"), "suggests holiday, got " + sugg);
        } finally {
            cleanup(f);
        }
    }

    public static void testRenameUndoRedo() throws Exception {
        Fixture f = fixture();
        try {
            History h = new History();
            Path original = f.home().resolve("Documents/Budget 2024.xlsx");
            h.run(new RenameCommand(f.indexer(), original.toString(), "Expenses 2024.xlsx"));
            check(Files.exists(f.home().resolve("Documents/Expenses 2024.xlsx")), "renamed on disk");
            check(!Files.exists(original), "old name gone");
            equal(List.of("Expenses 2024.xlsx"), names(f.search(), "expenses"), "found by new name");
            check(names(f.search(), "budget").isEmpty(), "not found by old name");

            h.undo();
            check(Files.exists(original), "undo renamed it back on disk");
            equal(List.of("Budget 2024.xlsx"), names(f.search(), "budget"), "found by old name after undo");

            h.redo();
            check(Files.exists(f.home().resolve("Documents/Expenses 2024.xlsx")), "redo renamed again");

            try {
                h.run(new RenameCommand(f.indexer(), f.home().resolve("Desktop/portfolio.key").toString(), "a/b"));
                throw new AssertionError("a slash in the name should be refused");
            } catch (UserError expected) {
                equal("invalid-name", expected.code(), "error code");
            }
        } finally {
            cleanup(f);
        }
    }

    public static void testHideFolderAndUndo() throws Exception {
        Fixture f = fixture();
        try {
            History h = new History();
            h.run(new HideCommand(f.indexer(), f.home().resolve("Documents").toString()));
            check(names(f.search(), "quarterly").isEmpty(), "hidden with its folder");
            check(names(f.search(), "meeting").isEmpty(), "nested files hidden too");
            h.undo();
            check(names(f.search(), "quarterly").contains("QuarterlyReport_2024.pdf"), "back after undo");
            check(names(f.search(), "meeting").contains("meeting-notes.md"), "nested back after undo");
        } finally {
            cleanup(f);
        }
    }

    public static void testRemoveAndAddFolder() throws Exception {
        Fixture f = fixture();
        try {
            Path extra = Files.createTempDirectory("qs-extra");
            write(extra, "zettelkasten.txt");
            History h = new History();
            h.run(FolderCommand.add(f.indexer(), extra.toString()));
            waitUntilReady(f.indexer());
            Thread.sleep(100);
            waitUntilReady(f.indexer());
            equal(List.of("zettelkasten.txt"), names(f.search(), "zettel"), "added folder is searchable");
            h.undo();
            check(names(f.search(), "zettel").isEmpty(), "gone after undo");
            try {
                FolderCommand.add(f.indexer(), f.home().resolve("Documents").toString());
                throw new AssertionError("a folder inside an indexed one should be refused");
            } catch (UserError expected) {
                equal("covered", expected.code(), "error code");
            }
            deleteTree(extra);
        } finally {
            cleanup(f);
        }
    }

    public static void testSaveAndLoad() throws Exception {
        Fixture f = fixture();
        try {
            Path file = f.data().resolve("roundtrip.bin");
            IndexStore.save(f.indexer().live(), file);
            Index loaded = IndexStore.load(file);
            check(loaded != null, "loads back");
            equal(f.indexer().live().liveFiles(), loaded.liveFiles(), "same file count");
            equal(f.indexer().live().tree.size(), loaded.tree.size(), "same key count");
            loaded.tree.checkInvariants();
        } finally {
            cleanup(f);
        }
    }

    @SuppressWarnings("unchecked")
    public static void testBenchmarkAnswersAgree() throws Exception {
        Fixture f = fixture();
        try {
            Map<String, Object> b = f.search().benchmark("rep", 5);
            equal(b.get("btreeMatches"), b.get("linearMatches"), "both methods find the same files");
            Map<String, Object> ins = f.search().inspect("report");
            List<Map<String, Object>> path = (List<Map<String, Object>>) ins.get("path");
            check(!path.isEmpty(), "inspector returns a path");
        } finally {
            cleanup(f);
        }
    }

    private static void cleanup(Fixture f) throws IOException {
        f.indexer().shutdown();
        deleteTree(f.home());
        deleteTree(f.data());
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var s = Files.walk(root)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
