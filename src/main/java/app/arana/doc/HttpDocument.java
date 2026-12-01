package app.arana.doc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.http.HttpLayout;
import com.editora.http.support.AtomicFileWrite;
import org.jspecify.annotations.Nullable;

/**
 * One {@code .http} file: its text (held with {@code \n} line ends, written back with the file's own), the
 * requests in it as the engine lays them out, and whether it differs from what is on disk.
 *
 * <p>The file stays the single source of truth: every form edit becomes a line replacement here, so whatever
 * Arana does not show (comments, spacing, scripts) is written back exactly as it was. That is what keeps the
 * file usable from Editora and from {@code editora http} / {@code arana http} on the command line.
 */
public final class HttpDocument {

    private final Path path;
    private String text;
    private String lineSeparator;
    private boolean trailingNewline;
    private List<HttpLayout.Layout> requests;
    private boolean dirty;
    private @Nullable FileTime diskTime;
    private long diskSize = -1;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Deque<Undo> undo = new ArrayDeque<>();

    /** The most undo steps kept per file; the oldest is dropped past it (PERF-11). */
    public static final int MAX_UNDO = 20;

    /** A file's modification time and size, as last read or written. */
    public record Stamp(@Nullable FileTime time, long size) {
        /** Reads the file's stamp. Blocking: off the FX thread. */
        public static Stamp of(Path path) {
            try {
                return new Stamp(Files.getLastModifiedTime(path), Files.size(path));
            } catch (IOException e) {
                return new Stamp(null, -1);
            }
        }
    }

    /** A file's text as read from disk, with its stamp. */
    public record DiskText(String raw, Stamp stamp) {
        /** Reads {@code path}. Blocking: off the FX thread. */
        public static DiskText read(Path path) throws IOException {
            return new DiskText(Files.readString(path, StandardCharsets.UTF_8), Stamp.of(path));
        }
    }

    /** What a save writes, taken on the FX thread; {@link #write} runs off it. */
    public record SaveJob(Path path, byte[] bytes, String text) {
        /** Writes the bytes, staged and moved into place. Blocking: off the FX thread. */
        public Stamp write() throws IOException {
            Files.createDirectories(path.getParent());
            AtomicFileWrite.writeIf(path, bytes, () -> true);
            return Stamp.of(path);
        }
    }

    /** One step the user can take back: the text before and after it. */
    private record Undo(String label, String before, String after) {}

    private HttpDocument(Path path, String raw) {
        this.path = path.toAbsolutePath().normalize();
        this.lineSeparator = raw.contains("\r\n") ? "\r\n" : "\n";
        String normalized = raw.replace("\r\n", "\n");
        this.trailingNewline = normalized.endsWith("\n") || normalized.isEmpty();
        this.text = normalized;
        this.requests = HttpLayout.of(text);
    }

    public static HttpDocument load(Path path) throws IOException {
        var doc = new HttpDocument(path, Files.readString(path, StandardCharsets.UTF_8));
        doc.stampDisk();
        return doc;
    }

    /** A new, unsaved document at {@code path}. */
    public static HttpDocument create(Path path, String text) {
        var doc = new HttpDocument(path, text);
        doc.dirty = true;
        return doc;
    }

    public Path path() {
        return path;
    }

    public Path folder() {
        return java.util.Objects.requireNonNull(path.getParent(), "a .http file is always in a folder");
    }

    public String fileName() {
        return String.valueOf(path.getFileName());
    }

    public String text() {
        return text;
    }

    public List<String> lines() {
        return Arrays.asList(text.split("\n", -1));
    }

    public List<HttpLayout.Layout> requests() {
        return requests;
    }

    public HttpLayout.@Nullable Layout request(int index) {
        return index >= 0 && index < requests.size() ? requests.get(index) : null;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    /** Replaces the whole text (the Source view, an import). */
    public void setText(String newText) {
        String normalized = newText.replace("\r\n", "\n");
        if (normalized.equals(text)) {
            return;
        }
        text = normalized;
        changed();
    }

    /** Replaces lines {@code [from, to)} with {@code replacement}; a no-op when nothing would change. */
    public void replaceLines(int from, int to, List<String> replacement) {
        List<String> lines = new ArrayList<>(lines());
        from = Math.max(0, Math.min(from, lines.size()));
        to = Math.max(from, Math.min(to, lines.size()));
        if (lines.subList(from, to).equals(replacement)) {
            return;
        }
        lines.subList(from, to).clear();
        lines.addAll(from, replacement);
        text = String.join("\n", lines);
        changed();
    }

    private void changed() {
        requests = HttpLayout.of(text);
        dirty = true;
        listeners.forEach(Runnable::run);
    }

    /** Writes the text with the file's own line ends, staged and moved into place so a crash never truncates it. */
    public void save() throws IOException {
        SaveJob job = saveJob();
        saved(job, job.write());
    }

    /** The bytes a save writes now, with the file's own line ends. FX thread; write them off it. */
    public SaveJob saveJob() {
        String out = text;
        if (trailingNewline && !out.endsWith("\n")) {
            out = out + "\n";
        }
        if (!lineSeparator.equals("\n")) {
            out = out.replace("\n", lineSeparator);
        }
        return new SaveJob(path, out.getBytes(StandardCharsets.UTF_8), text);
    }

    /** {@code job} is on disk with {@code stamp}: clean, unless the text changed while it was written. */
    public void saved(SaveJob job, Stamp stamp) {
        diskTime = stamp.time();
        diskSize = stamp.size();
        if (text.equals(job.text())) {
            dirty = false;
        }
    }

    /** Whether {@code now}, the file's stamp read off the FX thread, differs from the last read or write. */
    public boolean differsFrom(Stamp now) {
        return now.size() >= 0 && (!java.util.Objects.equals(now.time(), diskTime) || now.size() != diskSize);
    }

    /** Whether the file was changed by someone else (Editora, git, an editor) since it was read or saved. */
    public boolean changedOnDisk() {
        try {
            if (!Files.exists(path)) {
                return false;
            }
            return !Files.getLastModifiedTime(path).equals(diskTime) || Files.size(path) != diskSize;
        } catch (IOException e) {
            return false;
        }
    }

    /** Reads the file again, dropping unsaved edits. */
    public void reload() throws IOException {
        applyDisk(DiskText.read(path));
    }

    /** Takes the text read from disk (off the FX thread), dropping unsaved edits and the undo steps. */
    public void applyDisk(DiskText disk) {
        String raw = disk.raw();
        lineSeparator = raw.contains("\r\n") ? "\r\n" : "\n";
        String normalized = raw.replace("\r\n", "\n");
        trailingNewline = normalized.endsWith("\n") || normalized.isEmpty();
        text = normalized;
        requests = HttpLayout.of(text);
        dirty = false;
        diskTime = disk.stamp().time();
        diskSize = disk.stamp().size();
        undo.clear();
        listeners.forEach(Runnable::run);
    }

    // ---------------------------------------------------------------------------------------------------- undo

    /**
     * Records that the change from {@code before} to the current text, named {@code label} ("Remove header
     * Accept"), can be taken back (CONF-01: a removal with an undo needs no question).
     */
    public void recordUndo(String label, String before) {
        if (before.equals(text)) {
            return;
        }
        undo.push(new Undo(label, before, text));
        while (undo.size() > MAX_UNDO) {
            undo.removeLast();
        }
    }

    /** What {@link #undo} would take back, while nothing has changed since: else empty. */
    public Optional<String> undoLabel() {
        Undo u = undo.peek();
        return u != null && u.after().equals(text) ? Optional.of(u.label()) : Optional.empty();
    }

    /** Takes back the last recorded step, if nothing changed since; returns what it was. */
    public Optional<String> undo() {
        Undo u = undo.peek();
        if (u == null || !u.after().equals(text)) {
            return Optional.empty();
        }
        undo.pop();
        text = u.before();
        changed();
        return Optional.of(u.label());
    }

    private void stampDisk() {
        try {
            diskTime = Files.getLastModifiedTime(path);
            diskSize = Files.size(path);
        } catch (IOException e) {
            diskTime = null;
            diskSize = -1;
        }
    }

    // ------------------------------------------------------------------------------------------------- requests

    /** The text a new request gets: a titled section that sends nothing until a URL is typed. */
    public static List<String> newRequestLines(String title, String method, String url) {
        return List.of("### " + title, method + " " + url, "");
    }

    /** Appends a request section and returns its index. */
    public int appendRequest(List<String> sectionLines) {
        List<String> lines = new ArrayList<>(lines());
        while (!lines.isEmpty() && lines.getLast().isBlank()) {
            lines.removeLast();
        }
        if (!lines.isEmpty()) {
            lines.add("");
        }
        lines.addAll(sectionLines);
        text = String.join("\n", lines);
        changed();
        return requests.size() - 1;
    }

    /** Inserts a copy of request {@code index} right after it and returns the copy's index. */
    public int duplicateRequest(int index, String newTitle) {
        HttpLayout.Layout l = request(index);
        if (l == null) {
            return -1;
        }
        List<String> lines = lines();
        List<String> copy = new ArrayList<>();
        copy.add("### " + newTitle);
        for (int i = l.preludeStart(); i <= l.endLine(); i++) {
            String line = lines.get(i);
            if (!Sections.isNameLine(line)) {
                copy.add(line); // a copy keeps no @name: two requests must not answer to the same name
            }
        }
        copy.add("");
        int insertAt = l.sectionEnd();
        List<String> all = new ArrayList<>(lines);
        if (insertAt > 0 && insertAt <= all.size() && !all.get(insertAt - 1).isBlank()) {
            copy.addFirst("");
        }
        all.addAll(Math.min(insertAt, all.size()), copy);
        text = String.join("\n", all);
        changed();
        return index + 1;
    }

    /** Removes request {@code index}'s whole section. */
    public void deleteRequest(int index) {
        HttpLayout.Layout l = request(index);
        if (l == null) {
            return;
        }
        int from = l.separator();
        if (from < 0) {
            // A first request without ###: keep the file-level lines above it (variables), take its own comments.
            from = l.requestLine();
            List<String> lines = lines();
            while (from > l.preludeStart() && Sections.belongsToRequest(lines.get(from - 1))) {
                from--;
            }
        }
        replaceLines(from, l.sectionEnd(), List.of());
    }

    /** Moves request {@code index} one place up ({@code -1}) or down ({@code +1}); returns its new index. */
    public int moveRequest(int index, int direction) {
        int other = index + direction;
        HttpLayout.Layout a = request(Math.min(index, other));
        HttpLayout.Layout b = request(Math.max(index, other));
        if (a == null || b == null || a.separator() < 0) {
            return index; // the first section has no ### to move with: leave it
        }
        List<String> lines = lines();
        List<String> first = new ArrayList<>(lines.subList(a.separator(), a.sectionEnd()));
        List<String> second = new ArrayList<>(lines.subList(b.separator(), b.sectionEnd()));
        ensureTrailingBlank(first);
        ensureTrailingBlank(second);
        List<String> swapped = new ArrayList<>(second);
        swapped.addAll(first);
        replaceLines(a.separator(), b.sectionEnd(), swapped);
        return other;
    }

    private static void ensureTrailingBlank(List<String> section) {
        if (section.isEmpty() || !section.getLast().isBlank()) {
            section.add("");
        }
    }
}
