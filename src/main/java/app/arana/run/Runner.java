package app.arana.run;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import app.arana.doc.HttpDocument;
import com.editora.http.CapturedResponses;
import com.editora.http.HttpClientService;
import com.editora.http.HttpEnvironments;
import com.editora.http.HttpExchange;
import com.editora.http.HttpFile;
import com.editora.http.HttpLayout;
import com.editora.http.NodeResponseScripts;
import com.editora.http.ResponseScripts;
import com.editora.http.RunEnvironment;
import com.editora.http.SecretGate;
import org.jspecify.annotations.Nullable;

/**
 * Sends requests through Editora's engine exactly as Editora does: the same environment lookup, one chaining
 * session per file (cleared when the environment changes), the same secret and script trust questions, and
 * the same Node.js handlers. Results arrive on the FX thread.
 */
public final class Runner {

    /** Asks the user something on the FX thread; the worker thread waits for the answer. */
    public interface Prompts {
        /** Whether to use secrets ({@code reads}) and send to {@code hosts}; may also trust the folder. */
        Answer secrets(Path folder, List<String> reads, List<String> hosts);

        /** Whether to run the file's JavaScript handlers and pre-request scripts. */
        Answer scripts(Path folder);
    }

    public enum Answer {
        ALLOW_ONCE,
        TRUST_FOLDER,
        REFUSE
    }

    private final HttpClientService service = new HttpClientService(Platform::runLater);
    /**
     * Run All's: its callbacks stay on the worker, so progress goes straight into the caller's batcher instead of
     * one {@code runLater} per request (PERF-07); the final result is handed to the FX thread here.
     */
    private final HttpClientService batchService = new HttpClientService(Runnable::run);

    /** The most files whose chaining session is kept (PERF-11); the least recently used is dropped. */
    static final int MAX_SESSIONS = 50;

    private final Map<Path, CapturedResponses> sessions = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, CapturedResponses> eldest) {
            return size() > MAX_SESSIONS;
        }
    };
    private final AppState state;
    private final Prompts prompts;
    private final Supplier<@Nullable Path> projectRoot;
    private final History history;

    public Runner(AppState state, Prompts prompts, Supplier<@Nullable Path> projectRoot, History history) {
        this.state = state;
        this.prompts = prompts;
        this.projectRoot = projectRoot;
        this.history = history;
    }

    /** The env files Editora would use for {@code doc}. Blocking (reads them): off the FX thread. */
    public HttpEnvironments.EnvFiles envFiles(HttpDocument doc) {
        return HttpEnvironments.read(HttpEnvironments.forFile(doc.path(), projectRoot.get()));
    }

    /** The folder holding {@code doc}'s env files, where new ones are created. Blocking: off the FX thread. */
    public Path envDir(HttpDocument doc) {
        return java.util.Objects.requireNonNullElse(
                HttpEnvironments.envDir(doc.path(), projectRoot.get()), doc.folder());
    }

    /** {@code doc}'s env files as last read off the FX thread (FX thread only), or null before the first read. */
    private final Map<Path, HttpEnvironments.EnvFiles> envCache = new HashMap<>();

    public HttpEnvironments.@Nullable EnvFiles cachedEnv(HttpDocument doc) {
        return envCache.get(doc.path());
    }

    /** Reads {@code doc}'s env files off the FX thread, keeps them, then runs {@code then} on the FX thread. */
    public void loadEnv(HttpDocument doc, Runnable then) {
        long asked = envGeneration;
        Io.then(
                () -> envFiles(doc),
                files -> {
                    if (asked == envGeneration) { // not forgotten since: an env file did not change meanwhile (PERF-03)
                        envCache.put(doc.path(), files);
                    }
                    then.run();
                },
                e -> then.run());
    }

    /** Counts forgets, so an env read begun before an env file changed is not kept. */
    private long envGeneration;

    /** An env file changed: every file's environments are read again when next shown. */
    public void forgetEnvironments() {
        envGeneration++;
        envCache.clear();
    }

    /** The environment chosen for {@code doc}: the one in its (shared) history, else Arana's own choice. */
    public String environment(HttpDocument doc) {
        History.FileHistory h = history.get(doc);
        if (h != null && h.environment != null) {
            return h.environment;
        }
        return state.environments.getOrDefault(doc.path().toString(), "");
    }

    public void setEnvironment(HttpDocument doc, String env) {
        String e = env == null ? "" : env;
        state.chooseEnvironment(doc.path().toString(), e);
        state.saveSoon();
        history.setEnvironment(doc, e);
    }

    /** The chaining session of {@code doc}: named responses, {@code @capture} and {@code client.global} values. */
    public CapturedResponses session(HttpDocument doc) {
        CapturedResponses s = sessions.computeIfAbsent(doc.path(), p -> new CapturedResponses());
        s.resetUnlessEnvironment(environment(doc));
        return s;
    }

    /** A send or a Run All under way: cancel stops it, whether it is still being parsed or already on the wire. */
    public static final class Running {
        private volatile boolean cancelled;
        private volatile HttpClientService.@Nullable Handle handle;

        public void cancel() {
            cancelled = true;
            HttpClientService.Handle h = handle;
            if (h != null) {
                h.cancel();
            }
        }

        /** Takes the engine's handle on the FX thread; a cancel that came first reaches it at once. */
        void started(HttpClientService.Handle h) {
            handle = h;
            if (cancelled) {
                h.cancel();
            }
        }
    }

    /** Where requests are parsed: off the FX thread (PERF-01), one virtual thread per send. */
    private static void parseOff(Runnable work) {
        Thread.ofVirtual().name("arana-parse").start(work);
    }

    /**
     * Sends request {@code index}: it is parsed off the FX thread, then handed to the engine on it; {@code done} gets
     * the parsed request (for the history) and the exchange, on the FX thread. A cancel before the parse ends cancels
     * the run as soon as it starts, so {@code done} always comes.
     */
    public Running run(HttpDocument doc, int index, BiConsumer<HttpFile.Parsed, HttpExchange> done) {
        HttpLayout.Layout l = doc.request(index);
        if (l == null) {
            throw new IllegalArgumentException("No request " + index + " in " + doc.fileName());
        }
        HttpFile.Request request = l.request();
        var running = new Running();
        parseOff(() -> {
            HttpFile.Parsed parsed = HttpFile.parseRequest(request);
            Platform.runLater(() -> running.started(service.run(
                    parsed,
                    environmentOf(doc),
                    doc.folder(),
                    session(doc),
                    secretGate(doc),
                    scripts(doc),
                    ex -> done.accept(parsed, ex))));
        });
        return running;
    }

    /** Runs every request of {@code doc} in order, parsed off the FX thread first; {@code done} on the FX thread. */
    public Running runAll(
            HttpDocument doc, IntConsumer onStart, BiConsumer<List<HttpFile.Parsed>, List<HttpExchange>> done) {
        List<HttpFile.Request> requests =
                doc.requests().stream().map(HttpLayout.Layout::request).toList();
        var running = new Running();
        parseOff(() -> {
            List<HttpFile.Parsed> parsed =
                    requests.stream().map(HttpFile::parseRequest).toList();
            Platform.runLater(() -> running.started(batchService.runAll(
                    parsed,
                    environmentOf(doc),
                    doc.folder(),
                    session(doc),
                    secretGate(doc),
                    scripts(doc),
                    onStart,
                    results -> Platform.runLater(() -> done.accept(parsed, results)))));
        });
        return running;
    }

    /** Read on the worker for each run, as Editora does, so an env file edited in another app is seen at once. */
    private RunEnvironment environmentOf(HttpDocument doc) {
        String env = environment(doc);
        return () -> {
            HttpEnvironments.EnvFiles files = envFiles(doc);
            return new RunEnvironment.Snapshot(files.variables(env), files.problems());
        };
    }

    private SecretGate secretGate(HttpDocument doc) {
        Path folder = doc.folder();
        return (reads, hosts, cancelled) -> {
            if (state.isTrusted(folder)) {
                return SecretGate.Verdict.ALLOWED;
            }
            Answer a = onFx(cancelled, () -> prompts.secrets(folder, reads, hosts));
            return verdict(a, folder, cancelled);
        };
    }

    private ResponseScripts scripts(HttpDocument doc) {
        Path folder = doc.folder();
        NodeResponseScripts.Trust trust = new NodeResponseScripts.Trust() {
            @Override
            public SecretGate.Verdict allowRun(BooleanSupplier cancelled) {
                if (state.isTrusted(folder)) {
                    return SecretGate.Verdict.ALLOWED;
                }
                return verdict(onFx(cancelled, () -> prompts.scripts(folder)), folder, cancelled);
            }

            @Override
            public boolean isTrusted(Path script) {
                return state.isTrusted(script);
            }
        };
        Path shims = AppState.configDir().resolve("cache").resolve("http-scripts");
        return new NodeResponseScripts(
                new NodeResponseScripts.Settings(
                        true,
                        state.nodePath == null ? "" : state.nodePath,
                        java.time.Duration.ofSeconds(Math.max(1, Math.min(600, state.scriptTimeoutSeconds))),
                        shims,
                        null,
                        "",
                        projectRoot.get()),
                trust,
                doc.path(),
                folder);
    }

    private SecretGate.Verdict verdict(Answer a, Path folder, BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) {
            return SecretGate.Verdict.CANCELLED;
        }
        return switch (a) {
            case TRUST_FOLDER -> {
                Platform.runLater(() -> {
                    state.trust(folder);
                    state.saveSoon();
                });
                yield SecretGate.Verdict.ALLOWED;
            }
            case ALLOW_ONCE -> SecretGate.Verdict.ALLOWED;
            case REFUSE -> SecretGate.Verdict.REFUSED;
        };
    }

    /** Runs {@code question} on the FX thread and waits; a run cancelled meanwhile is never asked. */
    private static Answer onFx(BooleanSupplier cancelled, Supplier<Answer> question) {
        CompletableFuture<Answer> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                answer.complete(cancelled.getAsBoolean() ? Answer.REFUSE : question.get());
            } catch (RuntimeException e) {
                answer.complete(Answer.REFUSE);
            }
        });
        return answer.join();
    }

    /** Another folder was opened: the sessions and environments of the last one go. */
    public void forgetFolder() {
        sessions.clear();
        envGeneration++;
        envCache.clear();
    }

    public void shutdown() {
        batchService.shutdown();
        service.shutdown();
    }

    /** The project root for env lookup: the nearest VCS root above {@code folder}, else {@code folder}. */
    public static Path projectRootFor(Path folder) {
        for (Path p = folder.toAbsolutePath().normalize(); p != null; p = p.getParent()) {
            if (Files.exists(p.resolve(".git")) || Files.exists(p.resolve(".hg")) || Files.exists(p.resolve(".svn"))) {
                return p;
            }
        }
        return folder.toAbsolutePath().normalize();
    }
}
