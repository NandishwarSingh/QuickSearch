package quicksearch;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * Runs every public static void method whose name starts with "test" in the
 * listed classes. No framework, so the engine builds with nothing but a JDK.
 */
public final class TestRunner {
    private static final List<Class<?>> SUITES = List.of(
            BTreeTest.class,
            StructuresTest.class,
            TokenizerTest.class,
            EngineTest.class);

    public static void main(String[] args) throws Exception {
        int passed = 0, failed = 0;
        for (Class<?> suite : SUITES) {
            for (Method m : suite.getDeclaredMethods()) {
                if (!m.getName().startsWith("test") || !Modifier.isStatic(m.getModifiers())) continue;
                long t0 = System.nanoTime();
                try {
                    m.invoke(null);
                    passed++;
                    System.out.printf("  ok    %s.%s (%d ms)%n", suite.getSimpleName(), m.getName(),
                            (System.nanoTime() - t0) / 1_000_000);
                } catch (InvocationTargetException e) {
                    failed++;
                    System.out.printf("  FAIL  %s.%s: %s%n", suite.getSimpleName(), m.getName(), e.getCause());
                    e.getCause().printStackTrace(System.out);
                }
            }
        }
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void equal(Object expected, Object actual, String what) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError(what + ": expected " + expected + " but got " + actual);
    }
}
