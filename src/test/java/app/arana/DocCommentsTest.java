package app.arana;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** DOCS-15: a doc comment sits on its member; one stacked on another, with nothing between, documents nothing. */
class DocCommentsTest {

    /** A doc comment, then only blank lines or line comments, then another doc comment. */
    private static final Pattern STACKED = Pattern.compile(
            "/\\*\\*(?:(?!\\*/).)*?\\*/[ \\t]*\\n(?:[ \\t]*(?://[^\\n]*)?\\n)*[ \\t]*/\\*\\*", Pattern.DOTALL);

    @Test
    void noDocCommentIsStackedOnAnother() throws IOException {
        List<String> found = new ArrayList<>();
        for (String root : List.of("src/main/java", "src/test/java")) {
            try (Stream<Path> files = Files.walk(Path.of(root))) {
                for (Path file :
                        files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String text = Files.readString(file);
                    Matcher m = STACKED.matcher(text);
                    while (m.find()) {
                        long line = text.substring(0, m.start())
                                        .chars()
                                        .filter(c -> c == '\n')
                                        .count()
                                + 1;
                        found.add(file + ":" + line);
                    }
                }
            }
        }
        assertTrue(found.isEmpty(), "doc comments stacked on another at " + found);
    }
}
