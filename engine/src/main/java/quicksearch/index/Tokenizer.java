package quicksearch.index;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Splits file names into the words that go into the index.
 *
 * "QuarterlyReport_2024-final.pdf" gives the whole name plus quarterly,
 * report, 2024, final and pdf. Words break on punctuation, on a lower to
 * upper case change (camelCase) and between letters and digits.
 */
public final class Tokenizer {
    /** Keys longer than this are cut, so one absurd name can't bloat a node. */
    public static final int MAX_KEY = 96;

    private Tokenizer() {}

    public static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /** The key for a name as a whole. */
    public static String fullKey(String name) {
        String k = lower(name);
        return k.length() > MAX_KEY ? k.substring(0, MAX_KEY) : k;
    }

    public static Set<String> tokens(String name) {
        Set<String> out = new LinkedHashSet<>();
        if (name.isEmpty()) return out;
        out.add(fullKey(name));
        int start = -1;
        for (int i = 0; i <= name.length(); i++) {
            boolean boundary = i == name.length() || isBoundary(name, i);
            if (boundary) {
                if (start >= 0 && i > start) {
                    String w = lower(name.substring(start, i));
                    if (w.length() > MAX_KEY) w = w.substring(0, MAX_KEY);
                    out.add(w);
                }
                start = i < name.length() && Character.isLetterOrDigit(name.charAt(i)) ? i : -1;
            } else if (start < 0) {
                start = i;
            }
        }
        return out;
    }

    /** True if a word ends just before index i. */
    private static boolean isBoundary(String s, int i) {
        char c = s.charAt(i);
        if (!Character.isLetterOrDigit(c)) return true;
        if (i == 0) return false;
        char p = s.charAt(i - 1);
        if (!Character.isLetterOrDigit(p)) return true;
        if (Character.isLowerCase(p) && Character.isUpperCase(c)) return true;
        // "HTMLParser": the P starts a word because a lower case letter follows it.
        if (Character.isUpperCase(p) && Character.isUpperCase(c)
                && i + 1 < s.length() && Character.isLowerCase(s.charAt(i + 1))) return true;
        return Character.isDigit(p) != Character.isDigit(c);
    }

    /**
     * Search terms from what the user typed: lower case, split on spaces and
     * punctuation, duplicates removed. "report.pdf" becomes [report, pdf].
     */
    public static List<String> queryTerms(String query) {
        Set<String> out = new LinkedHashSet<>();
        StringBuilder w = new StringBuilder();
        String q = lower(query);
        for (int i = 0; i <= q.length(); i++) {
            char c = i < q.length() ? q.charAt(i) : ' ';
            if (Character.isLetterOrDigit(c)) {
                w.append(c);
            } else if (w.length() > 0) {
                out.add(w.length() > MAX_KEY ? w.substring(0, MAX_KEY) : w.toString());
                w.setLength(0);
            }
        }
        return new ArrayList<>(out);
    }

    /**
     * Whether name has a word starting with term (term already lower case),
     * worked out without building the token set. The linear-scan baseline in
     * the benchmark uses this, so both sides answer the same question.
     */
    public static boolean hasWordPrefix(String name, String term) {
        return hasWordPrefix(name, lower(name), term);
    }

    /** Same, with the lower-case name already at hand. Word breaks come from the original casing. */
    public static boolean hasWordPrefix(String name, String lowerName, String term) {
        int n = name.length(), m = term.length();
        if (m == 0) return true;
        if (lowerName.length() != n) return hasWordPrefixSlow(name, term);
        // The whole name is a key too, so a prefix of it counts.
        if (lowerName.startsWith(term)) return true;
        int start = -1;
        for (int i = 0; i <= n; i++) {
            boolean boundary = i == n || isBoundary(name, i);
            if (boundary) {
                if (start >= 0 && i - start >= m && lowerName.startsWith(term, start)) return true;
                start = i < n && Character.isLetterOrDigit(name.charAt(i)) ? i : -1;
            } else if (start < 0) {
                start = i;
            }
        }
        return false;
    }

    /** For the rare name whose lower-case form has a different length. */
    private static boolean hasWordPrefixSlow(String name, String term) {
        int n = name.length(), m = term.length();
        if (name.regionMatches(true, 0, term, 0, m)) return true;
        int start = -1;
        for (int i = 0; i <= n; i++) {
            boolean boundary = i == n || isBoundary(name, i);
            if (boundary) {
                if (start >= 0 && i - start >= m && name.regionMatches(true, start, term, 0, m)) return true;
                start = i < n && Character.isLetterOrDigit(name.charAt(i)) ? i : -1;
            } else if (start < 0) {
                start = i;
            }
        }
        return false;
    }
}
