package app.arana.doc;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/** A folder of {@code .http} / {@code .rest} files: what the sidebar shows. */
public final class Workspace {

    private static final Set<String> SKIP = Set.of(
            ".git",
            ".hg",
            ".svn",
            "node_modules",
            "target",
            "build",
            "dist",
            "out",
            ".idea",
            ".gradle",
            ".venv",
            "venv",
            "__pycache__");
    static final int MAX_DEPTH = 8;

    private final Path root;
    private final Map<Path, HttpDocument> documents = new LinkedHashMap<>();

    public Workspace(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public Path root() {
        return root;
    }

    public String name() {
        Path n = root.getFileName();
        return n == null ? root.toString() : n.toString();
    }

    public List<HttpDocument> documents() {
        return new ArrayList<>(documents.values());
    }

    /** Finds the folder's request files; files already open keep their document (and unsaved edits). */
    public void scan() throws IOException {
        List<Path> found = new ArrayList<>();
        Files.walkFileTree(root, Set.of(), MAX_DEPTH, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return !dir.equals(root) && skips(dir) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile() && isRequestFile(file)) {
                    found.add(file.toAbsolutePath().normalize());
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort((a, b) -> root.relativize(a)
                .toString()
                .compareToIgnoreCase(root.relativize(b).toString()));
        Map<Path, HttpDocument> next = new LinkedHashMap<>();
        for (Path p : found) {
            HttpDocument doc = documents.get(p);
            if (doc == null) {
                try {
                    doc = HttpDocument.load(p);
                } catch (IOException e) {
                    continue;
                }
            }
            next.put(p, doc);
        }
        documents.values().stream().filter(HttpDocument::isDirty).forEach(d -> next.putIfAbsent(d.path(), d));
        documents.clear();
        documents.putAll(next);
    }

    /** Adds {@code doc}, keeping the files in the order the sidebar shows them (by relative path). */
    public void add(HttpDocument doc) {
        documents.put(doc.path(), doc);
        var sorted = new ArrayList<>(documents.values());
        sorted.sort((x, y) -> root.relativize(x.path())
                .toString()
                .compareToIgnoreCase(root.relativize(y.path()).toString()));
        documents.clear();
        sorted.forEach(d -> documents.put(d.path(), d));
    }

    public @Nullable HttpDocument get(Path path) {
        return documents.get(path.toAbsolutePath().normalize());
    }

    public void remove(HttpDocument doc) {
        documents.remove(doc.path());
    }

    public String relative(HttpDocument doc) {
        return doc.path().startsWith(root)
                ? root.relativize(doc.path()).toString()
                : doc.path().toString();
    }

    /** A folder Arana neither lists nor watches (version control, build output, dependencies). */
    static boolean skips(Path dir) {
        return SKIP.contains(String.valueOf(dir.getFileName()));
    }

    public static boolean isEnvFile(Path p) {
        String n = String.valueOf(p.getFileName());
        return n.equals("http-client.env.json") || n.equals("http-client.private.env.json");
    }

    public static boolean isRequestFile(Path p) {
        String n = String.valueOf(p.getFileName()).toLowerCase();
        return n.endsWith(".http") || n.endsWith(".rest");
    }
}
