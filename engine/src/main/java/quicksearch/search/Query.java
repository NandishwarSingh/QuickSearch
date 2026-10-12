package quicksearch.search;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import quicksearch.index.FileKind;

/** A parsed search request. */
public record Query(String text, Set<FileKind> kinds, Modified modified, Sort sort, int limit) {

    public enum Sort { RELEVANCE, NAME, MODIFIED, SIZE }

    public enum Modified {
        ANY(0), DAY(1), WEEK(7), MONTH(30), YEAR(365);

        final long days;

        Modified(long days) {
            this.days = days;
        }
    }

    public static final int MAX_LIMIT = 500;

    @SuppressWarnings("unchecked")
    public static Query from(Map<String, Object> p) {
        String text = String.valueOf(p.getOrDefault("text", "")).strip();
        Set<FileKind> kinds = EnumSet.noneOf(FileKind.class);
        Object k = p.get("kinds");
        if (k instanceof List<?> list) {
            for (Object o : list) {
                FileKind fk = FileKind.byId(String.valueOf(o));
                if (fk != null) kinds.add(fk);
            }
        }
        Modified modified = parse(Modified.class, p.get("modified"), Modified.ANY);
        Sort sort = parse(Sort.class, p.get("sort"), Sort.RELEVANCE);
        int limit = 100;
        if (p.get("limit") instanceof Number n) limit = Math.max(1, Math.min(MAX_LIMIT, n.intValue()));
        return new Query(text, kinds, modified, sort, limit);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, Object v, E fallback) {
        if (v == null) return fallback;
        try {
            return Enum.valueOf(type, String.valueOf(v).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    String cacheKey() {
        return text.toLowerCase(Locale.ROOT) + "|" + kinds + "|" + modified + "|" + sort + "|" + limit;
    }
}
