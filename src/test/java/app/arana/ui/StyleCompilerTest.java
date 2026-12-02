package app.arana.ui;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PERF-17: every stylesheet gets a precompiled .bss beside it, without a toolkit. */
class StyleCompilerTest {

    @Test
    void everyStylesheetGetsItsBinary(@TempDir Path dir) throws Exception {
        for (String name : List.of("arana.css", "ui-font.css")) {
            try (InputStream in = StyleCompilerTest.class.getResourceAsStream("/app/arana/" + name)) {
                Files.write(dir.resolve(name), in.readAllBytes());
            }
        }
        List<Path> written = StyleCompiler.compile(dir);
        assertEquals(List.of(dir.resolve("arana.bss"), dir.resolve("ui-font.bss")), written);
        for (Path bss : written) {
            assertTrue(Files.size(bss) > 0, bss + " is empty");
        }
        assertEquals(Path.of("x/app.bss"), StyleCompiler.binaryOf(Path.of("x/app.css")));
    }
}
