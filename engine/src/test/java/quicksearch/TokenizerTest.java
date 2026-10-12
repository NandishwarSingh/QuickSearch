package quicksearch;

import static quicksearch.TestRunner.check;
import static quicksearch.TestRunner.equal;

import java.util.List;
import java.util.Set;
import quicksearch.index.FileKind;
import quicksearch.index.Tokenizer;

public final class TokenizerTest {

    public static void testSplitsWordsCaseAndDigits() {
        Set<String> t = Tokenizer.tokens("QuarterlyReport_2024-final.pdf");
        equal(List.of("quarterlyreport_2024-final.pdf", "quarterly", "report", "2024", "final", "pdf"),
                List.copyOf(t), "tokens");
    }

    public static void testAcronymsAndNumbers() {
        equal(List.of("htmlparser.java", "html", "parser", "java"), List.copyOf(Tokenizer.tokens("HTMLParser.java")),
                "acronym then word");
        equal(List.of("ipv6notes", "i", "pv", "6", "notes"), List.copyOf(Tokenizer.tokens("IPv6Notes")), "digits split");
    }

    public static void testQueryTerms() {
        equal(List.of("report", "pdf"), Tokenizer.queryTerms("  Report.PDF "), "query terms");
        equal(List.of(), Tokenizer.queryTerms(" .. -- "), "punctuation only");
    }

    public static void testWordPrefixAgreesWithTokens() {
        String[] names = {"QuarterlyReport_2024-final.pdf", "HTMLParser.java", "notes", "_draft v2.txt",
                "MyFile.TXT", "a", "IPv6Notes"};
        String[] terms = {"rep", "report", "quarterlyrep", "2024", "fin", "pdf", "pars", "html", "draft", "v2",
                "myfile", "file", "txt", "ipv6", "notes", "x", "portf"};
        for (String n : names) {
            Set<String> toks = Tokenizer.tokens(n);
            for (String term : terms) {
                boolean viaTokens = toks.stream().anyMatch(k -> k.startsWith(term));
                equal(viaTokens, Tokenizer.hasWordPrefix(n, term), "hasWordPrefix(" + n + ", " + term + ")");
            }
        }
    }

    public static void testKinds() {
        equal(FileKind.DOCUMENT, FileKind.of("Thesis.PDF", false), "pdf");
        equal(FileKind.FOLDER, FileKind.of("Photos", true), "folder");
        equal(FileKind.APP, FileKind.of("Safari.app", false), "app bundle");
        check(FileKind.isPackage("Safari.app"), "apps are packages");
        check(!FileKind.isPackage("src"), "plain folders are not");
        equal(FileKind.OTHER, FileKind.of("Makefile", false), "no extension");
    }
}
