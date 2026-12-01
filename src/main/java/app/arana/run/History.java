package app.arana.run;

import app.arana.doc.HttpDocument;

import com.editora.http.HttpExchange;
import com.editora.http.HttpFile;
import com.editora.http.history.HistoryEntries;
import com.editora.http.history.HttpHistory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javafx.application.Platform;

import org.jspecify.annotations.Nullable;

/**
 * Response history per {@code .http} file, in Editora's history files by default: what Arana runs shows up in
 * Editora's History and the other way round, and both keep the environment chosen for the file there. Reads and
 * writes happen on one background thread; callbacks come back on the FX thread.
 */
public final class History {

    /** One file's history as Arana holds it: newest first. */
    public static final class FileHistory {
        public final List<HttpHistory.Response> responses = new ArrayList<>();
        /** Keys of the entries this app has held (for the merge); capped at {@link #MAX_SEEN}, oldest dropped. */
        final Set<String> seen = new java.util.LinkedHashSet<>();

        void see(String key) {
            seen.remove(key);
            seen.add(key);
            var it = seen.iterator();
            while (seen.size() > MAX_SEEN && it.hasNext()) {
                it.next();
                it.remove();
            }
        }
        long clearedAt;
        public @Nullable String environment;
        boolean loaded;
        /** Counts changes made here; a save's answer is applied only if none came after it (PERF-03). */
        int changes;
        public List<String> problems = List.of();
    }

    /** The most entry keys remembered per file (PERF-11); far more than the 10 entries a file keeps. */
    static final int MAX_SEEN = 200;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "arana-history");
        t.setDaemon(true);
        return t;
    });
    /** The most files whose history is held in memory (PERF-11); the least recently used is dropped. */
    static final int MAX_FILES = 50;

    private final Map<Path, FileHistory> files = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, FileHistory> eldest) {
            return size() > MAX_FILES;
        }
    };

    /** Another folder was opened: the histories held for the last one go (they stay on disk). */
    public void forgetFolder() {
        files.clear();
    }
    private HttpHistory store;
    private Consumer<String> onProblem = s -> {};

    public History(Path configDir) {
        this.store = new HttpHistory(configDir);
    }

    /** Where history is kept: Editora's config folder to share it, or Arana's own. */
    public static Path configDir(AppState state) {
        return state.shareHistoryWithEditora ? HttpHistory.editoraConfigDir() : AppState.configDir();
    }

    public void setOnProblem(Consumer<String> onProblem) {
        this.onProblem = onProblem;
    }

    /** Switches stores (the Sharing setting): everything is read again from the new place. */
    public void moveTo(Path configDir) {
        store = new HttpHistory(configDir);
        files.clear();
    }

    public Path folder() {
        return store.dir();
    }

    public @Nullable FileHistory get(HttpDocument doc) {
        FileHistory h = files.get(doc.path());
        return h != null && h.loaded ? h : null;
    }

    /** Reads {@code doc}'s history once, then calls {@code then} on the FX thread. */
    public void load(HttpDocument doc, Consumer<FileHistory> then) {
        FileHistory known = files.get(doc.path());
        if (known != null && known.loaded) {
            then.accept(known);
            return;
        }
        Path path = doc.path();
        HttpHistory s = store;
        int asOf = known == null ? 0 : known.changes;
        worker.execute(() -> {
            HttpHistory.Stored stored = s.load(path);
            Platform.runLater(() -> {
                if (s != store) {
                    return; // the store changed while reading
                }
                FileHistory h = files.computeIfAbsent(path, p -> new FileHistory());
                if (h.changes != asOf) {
                    // A run or a clear came while reading: its save merges with the disk and brings the rest (PERF-03).
                    h.loaded = true;
                    then.accept(h);
                    return;
                }
                h.responses.clear();
                h.responses.addAll(stored.responses);
                stored.responses.forEach(r -> h.see(HttpHistory.entryKey(r)));
                h.clearedAt = stored.clearedAt;
                // A file Editora never saved keeps Arana's own choice, as Editora does.
                h.environment = stored.file == null || stored.file.isEmpty() ? null : stored.environment;
                h.problems = stored.problems;
                h.loaded = true;
                if (!stored.problems.isEmpty()) {
                    onProblem.accept("History of " + path.getFileName() + ": " + String.join("; ", stored.problems));
                }
                then.accept(h);
            });
        });
    }

    /** Records a run of request {@code index} ({@code request} as it was parsed) and saves; {@code @no-log} is skipped. */
    public void record(HttpDocument doc, HttpExchange ex, HttpFile.Parsed request, int index, long at, String env) {
        if (ex.details() != null && ex.details().noLog()) {
            return;
        }
        long landed = System.currentTimeMillis();
        // Masking the secrets and hashing the request is work for the history's thread, not the FX thread.
        worker.execute(() -> {
            HttpHistory.Response r = HistoryEntries.toStored(ex, request, index, at, landed, env);
            Platform.runLater(() -> {
                FileHistory h = files.computeIfAbsent(doc.path(), p -> new FileHistory());
                h.responses.addFirst(r);
                while (h.responses.size() > HttpHistory.MAX_RESPONSES) {
                    h.responses.removeLast();
                }
                h.see(HttpHistory.entryKey(r));
                h.environment = env;
                h.changes++;
                save(doc, h);
            });
        });
    }

    public void setEnvironment(HttpDocument doc, String env) {
        FileHistory h = files.computeIfAbsent(doc.path(), p -> new FileHistory());
        h.environment = env;
        h.changes++;
        save(doc, h);
    }

    /** Clears {@code doc}'s history, in both apps: no one brings back an entry from before now. */
    public void clear(HttpDocument doc) {
        FileHistory h = files.computeIfAbsent(doc.path(), p -> new FileHistory());
        h.responses.clear();
        h.clearedAt = System.currentTimeMillis();
        h.changes++;
        save(doc, h);
    }

    /** The newest saved entry of request {@code index} (by name, else position and method), or null. */
    public HttpHistory.@Nullable Response latest(HttpDocument doc, @Nullable String name, int index, String method) {
        FileHistory h = get(doc);
        if (h == null) {
            return null;
        }
        String want = HttpHistory.requestKey(name, index, method, "");
        for (HttpHistory.Response r : h.responses) {
            if (HttpHistory.requestKey(r.name(), r.requestIndex(), r.method(), "").equals(want)) {
                return r;
            }
        }
        return null;
    }

    private void save(HttpDocument doc, FileHistory h) {
        HttpHistory.Stored mine = new HttpHistory.Stored();
        mine.environment = h.environment == null ? "" : h.environment;
        mine.clearedAt = h.clearedAt;
        mine.responses.addAll(h.responses.subList(0, Math.min(HttpHistory.MAX_RESPONSES, h.responses.size())));
        Set<String> seen = Set.copyOf(h.seen);
        Path path = doc.path();
        HttpHistory s = store;
        int asOf = h.changes;
        worker.execute(() -> {
            try {
                HttpHistory.Stored saved = s.saveMerged(path, mine, seen);
                Platform.runLater(() -> {
                    // A newer record, clear or environment change made since: its own save brings the merge back.
                    if (s == store && h.changes == asOf) {
                        h.responses.clear();
                        h.responses.addAll(saved.responses); // now includes what the other app saved meanwhile
                        saved.responses.forEach(r -> h.see(HttpHistory.entryKey(r)));
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> onProblem.accept("History not saved: " + e.getMessage()));
            }
        });
    }

    public void shutdown() {
        worker.shutdown();
        try {
            worker.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
