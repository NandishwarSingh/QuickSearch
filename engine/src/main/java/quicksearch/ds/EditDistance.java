package quicksearch.ds;

/**
 * Levenshtein distance by dynamic programming, limited to a maximum distance.
 *
 * Only a diagonal band of width 2*max+1 can hold values <= max, so the table
 * is filled one row at a time inside that band and the whole thing gives up
 * as soon as a row has nothing left under the limit. That makes checking a
 * typo against tens of thousands of index keys cheap.
 */
public final class EditDistance {
    private EditDistance() {}

    /** The distance between a and b, or max + 1 if it is larger than max. */
    public static int bounded(String a, String b, int max) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > max) return max + 1;
        int big = max + 1;
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j <= max ? j : big;
        for (int i = 1; i <= n; i++) {
            int from = Math.max(1, i - max);
            int to = Math.min(m, i + max);
            cur[0] = i <= max ? i : big;
            if (from > 1) cur[from - 1] = big;
            int rowMin = cur[0];
            char ca = a.charAt(i - 1);
            for (int j = from; j <= to; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
                if (v > big) v = big;
                cur[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (to < m) cur[to + 1] = big;
            if (rowMin > max) return big;
            int[] swap = prev;
            prev = cur;
            cur = swap;
        }
        return Math.min(prev[m], big);
    }
}
