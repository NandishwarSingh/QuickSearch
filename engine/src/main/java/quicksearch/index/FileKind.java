package quicksearch.index;

import java.util.HashMap;
import java.util.Map;

/** What a file is, worked out from its extension. Used for filters and icons. */
public enum FileKind {
    FOLDER("folder"),
    APP("app"),
    DOCUMENT("document"),
    IMAGE("image"),
    AUDIO("audio"),
    VIDEO("video"),
    CODE("code"),
    ARCHIVE("archive"),
    OTHER("other");

    public final String id;

    FileKind(String id) {
        this.id = id;
    }

    private static final Map<String, FileKind> BY_EXT = new HashMap<>();
    private static final Map<String, FileKind> BY_ID = new HashMap<>();

    private static void map(FileKind k, String... exts) {
        for (String e : exts) BY_EXT.put(e, k);
    }

    static {
        map(DOCUMENT, "pdf", "doc", "docx", "txt", "md", "rtf", "rtfd", "pages", "key", "numbers", "ppt", "pptx",
                "xls", "xlsx", "csv", "odt", "ods", "odp", "epub", "tex");
        map(IMAGE, "png", "jpg", "jpeg", "gif", "heic", "heif", "webp", "svg", "tif", "tiff", "bmp", "raw", "cr2",
                "nef", "psd", "ai", "sketch", "fig", "ico", "icns");
        map(AUDIO, "mp3", "wav", "m4a", "flac", "aac", "ogg", "aiff", "opus");
        map(VIDEO, "mp4", "mov", "mkv", "avi", "webm", "m4v", "wmv");
        map(CODE, "java", "js", "mjs", "ts", "tsx", "jsx", "py", "c", "h", "cpp", "hpp", "cc", "rs", "go", "rb",
                "swift", "kt", "kts", "html", "css", "scss", "json", "xml", "yml", "yaml", "toml", "sh", "zsh", "sql",
                "php", "cs", "dart", "lua", "r", "ipynb", "gradle", "xcodeproj", "xcworkspace", "playground");
        map(ARCHIVE, "zip", "tar", "gz", "tgz", "bz2", "xz", "rar", "7z", "dmg", "pkg", "iso", "jar");
        map(APP, "app");
        for (FileKind k : values()) BY_ID.put(k.id, k);
    }

    /** macOS shows these folders as single files, so the crawler doesn't go inside them. */
    private static final java.util.Set<String> PACKAGES = java.util.Set.of(
            "app", "bundle", "framework", "plugin", "kext", "photoslibrary", "musiclibrary", "pages", "key", "numbers",
            "rtfd", "xcodeproj", "xcworkspace", "playground", "xcassets", "lproj", "appex", "prefpane", "qlgenerator");

    public static String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) return "";
        return Tokenizer.lower(name.substring(dot + 1));
    }

    public static boolean isPackage(String dirName) {
        return PACKAGES.contains(extension(dirName));
    }

    public static FileKind of(String name, boolean isDirectory) {
        if (isDirectory) return FOLDER;
        return BY_EXT.getOrDefault(extension(name), OTHER);
    }

    public static FileKind byId(String id) {
        return BY_ID.get(id);
    }
}
