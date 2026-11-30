package app.arana.run;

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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import javafx.application.Platform;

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

    public enum Answer { ALLOW_ONCE, TRUST_FOLDER, REFUSE }

    private final HttpClientService service = new HttpClientService(Platform::runLater);
    private final Map<Path, CapturedResponses> sessions = new HashMap<>();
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

    /** The env files Editora would use for {@code doc}. */
    public HttpEnvironments.EnvFiles envFiles(HttpDocument doc) {
        return HttpEnvironments.read(HttpEnvironments.forFile(doc.path(), projectRoot.get()));
    }

    /** The folder holding {@code doc}'s env files, where new ones are created. */
    public Path envDir(HttpDocument doc) {
        return HttpEnvironments.envDir(doc.path(), projectRoot.get());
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
        state.environments.put(doc.path().toString(), e);
        state.save();
        history.setEnvironment(doc, e);
    }

    /** The chaining session of {@code doc}: named responses, {@code @capture} and {@code client.global} values. */
    public CapturedResponses session(HttpDocument doc) {
        CapturedResponses s = sessions.computeIfAbsent(doc.path(), p -> new CapturedResponses());
        s.resetUnlessEnvironment(environment(doc));
        return s;
    }

    public HttpClientService.Handle run(HttpDocument doc, int index, Consumer<HttpExchange> done) {
        HttpLayout.Layout l = doc.request(index);
        if (l == null) {
            throw new IllegalArgumentException("No request " + index + " in " + doc.fileName());
        }
        HttpFile.Parsed parsed = HttpFile.parseRequest(l.request());
        return service.run(parsed, environmentOf(doc), doc.folder(), session(doc), secretGate(doc), scripts(doc), done);
    }

    public HttpClientService.Handle runAll(
            HttpDocument doc, IntConsumer onStart, Consumer<List<HttpExchange>> done) {
        List<HttpFile.Parsed> parsed =
                doc.requests().stream().map(l -> HttpFile.parseRequest(l.request())).toList();
        return service.runAll(
                parsed, environmentOf(doc), doc.folder(), session(doc), secretGate(doc), scripts(doc), onStart, done);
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
                    state.save();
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

    public void shutdown() {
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
