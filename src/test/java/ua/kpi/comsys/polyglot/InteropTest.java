package ua.kpi.comsys.polyglot;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import ua.kpi.comsys.java.HybridApp;
import ua.kpi.comsys.polyglot.java.JavaRateRepository;
import ua.kpi.comsys.polyglot.kotlin.CurrencyRiskProcessor;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;

import static org.junit.jupiter.api.Assertions.*;

class InteropTest {
    @Test
    void extensionReturnsExpectedHeader() {
        assertEquals("[PROVIDER: FX-RISK-25]", RepositoryExtensionsKt.formattedHeader(new JavaRateRepository()));
    }

    @Test
    void exposesStaticExtensionMethod() throws Exception {
        var method = RepositoryExtensionsKt.class.getMethod("formattedHeader", JavaRateRepository.class);
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertEquals(String.class, method.getReturnType());
    }

    @Test
    void exposesSixJavaFriendlyOverloads() throws Exception {
        var type = CurrencyRiskProcessor.class;
        var signatures = List.of(
                new Class<?>[]{List.class},
                new Class<?>[]{List.class, BigDecimal.class},
                new Class<?>[]{List.class, BigDecimal.class, String.class},
                new Class<?>[]{type, List.class},
                new Class<?>[]{type, List.class, BigDecimal.class},
                new Class<?>[]{type, List.class, BigDecimal.class, String.class}
        );
        assertEquals(6L, Arrays.stream(type.getDeclaredMethods())
                .filter(method -> method.getName().equals("convertBatchAsync"))
                .count());
        for (var signature : signatures) {
            var method = type.getMethod("convertBatchAsync", signature);
            assertEquals(signature[0] == type, Modifier.isStatic(method.getModifiers()));
            assertEquals(CompletableFuture.class, method.getReturnType());
            assertArrayEquals(new Class<?>[]{IllegalArgumentException.class}, method.getExceptionTypes());
        }
    }

    @Test
    @ResourceLock(Resources.SYSTEM_OUT)
    void hybridApplicationPrintsConversionResults() {
        var original = System.out;
        var output = new ByteArrayOutputStream();
        try (var capture = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            HybridApp.main(new String[0]);
        } finally {
            System.setOut(original);
        }
        var text = output.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("=== Java 25 - Kotlin Polyglot Interop Application ==="));
        assertTrue(text.contains("Extension Result: [PROVIDER: FX-RISK-25]"));
        assertTrue(text.contains("[90.9000, 10.10, 90.9000]"));
    }
}