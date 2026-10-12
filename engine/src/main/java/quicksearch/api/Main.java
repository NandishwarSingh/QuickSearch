package quicksearch.api;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import quicksearch.index.Crawler;
import quicksearch.index.Indexer;
import quicksearch.index.Settings;
import quicksearch.search.SearchEngine;

/**
 * Entry point. The desktop shell starts this as a child process and talks to
 * it over stdin and stdout; when the shell goes away stdin closes, and the
 * engine saves its index and exits.
 *
 *   java -jar quicksearch-engine.jar --data-dir <folder> [--home <folder>]
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        String home = System.getProperty("user.home");
        Path dataDir = null;
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--data-dir")) dataDir = Path.of(args[++i]);
            else if (args[i].equals("--home")) home = args[++i];
        }
        if (dataDir == null) dataDir = Path.of(home, ".quicksearch");
        Files.createDirectories(dataDir);

        // stdout carries the protocol, so nothing else may print there.
        PrintStream protocol = new PrintStream(new FileOutputStream(FileDescriptor.out), false, StandardCharsets.UTF_8);
        System.setOut(System.err);

        Settings settings = Settings.load(dataDir.resolve("settings.json"), home);
        Server[] server = new Server[1];
        Indexer indexer = new Indexer(dataDir, settings, (name, data) -> server[0].event(name, data));
        SearchEngine search = new SearchEngine(indexer, Crawler.defaultThreads());
        server[0] = new Server(indexer, search, home, protocol);

        indexer.start();
        server[0].send(quicksearch.json.Json.obj("event", "engine.ready", "data", null));
        server[0].serve(System.in);

        server[0].shutdown();
        indexer.shutdown();
        System.exit(0);
    }
}
