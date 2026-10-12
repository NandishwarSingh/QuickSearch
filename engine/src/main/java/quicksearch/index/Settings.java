package quicksearch.index;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import quicksearch.json.Json;

/** What to index and what to leave out. Saved as settings.json in the data folder. */
public final class Settings {
    public final List<String> roots = new ArrayList<>();
    /** Exact paths the user hid; the crawler skips them on every rebuild. */
    public final Set<String> hidden = new LinkedHashSet<>();
    /** Folder names skipped wherever they appear. */
    public final Set<String> skipNames = new LinkedHashSet<>();
    /** Absolute paths that are never worth crawling. */
    public final Set<String> skipPaths = new LinkedHashSet<>();
    public boolean includeHidden;
    public boolean configured;

    public static final List<String> DEFAULT_SKIP_NAMES = List.of(
            "node_modules", "Library", ".Trash", ".git", "__pycache__", ".venv", "venv", "DerivedData", "Pods",
            ".gradle", ".cache", "Caches");

    public static final List<String> DEFAULT_SKIP_PATHS = List.of(
            "/System", "/private", "/dev", "/Volumes", "/cores", "/proc", "/sys", "/usr/lib", "/var");

    public static Settings defaults(String home) {
        Settings s = new Settings();
        s.roots.add(home);
        if (Files.isDirectory(Path.of("/Applications"))) s.roots.add("/Applications");
        s.skipNames.addAll(DEFAULT_SKIP_NAMES);
        s.skipPaths.addAll(DEFAULT_SKIP_PATHS);
        return s;
    }

    public synchronized boolean skipsName(String name) {
        if (!includeHidden && name.startsWith(".")) return true;
        return skipNames.contains(name);
    }

    public synchronized boolean skipsPath(String path) {
        return skipPaths.contains(path) || hidden.contains(path);
    }

    public synchronized void save(Path file) throws IOException {
        Map<String, Object> m = Json.obj(
                "roots", roots,
                "hidden", new ArrayList<>(hidden),
                "skipNames", new ArrayList<>(skipNames),
                "skipPaths", new ArrayList<>(skipPaths),
                "includeHidden", includeHidden,
                "configured", configured);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, Json.write(m), StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    @SuppressWarnings("unchecked")
    public static Settings load(Path file, String home) {
        Settings s = defaults(home);
        if (!Files.isRegularFile(file)) return s;
        try {
            Map<String, Object> m = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8));
            s.roots.clear();
            s.skipNames.clear();
            s.skipPaths.clear();
            for (Object o : (List<Object>) m.getOrDefault("roots", List.of())) s.roots.add((String) o);
            for (Object o : (List<Object>) m.getOrDefault("hidden", List.of())) s.hidden.add((String) o);
            for (Object o : (List<Object>) m.getOrDefault("skipNames", DEFAULT_SKIP_NAMES)) s.skipNames.add((String) o);
            for (Object o : (List<Object>) m.getOrDefault("skipPaths", DEFAULT_SKIP_PATHS)) s.skipPaths.add((String) o);
            s.includeHidden = Boolean.TRUE.equals(m.get("includeHidden"));
            s.configured = Boolean.TRUE.equals(m.get("configured"));
        } catch (RuntimeException | IOException e) {
            System.err.println("settings unreadable, using defaults: " + e);
            return defaults(home);
        }
        return s;
    }
}
