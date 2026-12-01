package app.arana.run;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What Arana remembers between runs, in {@code $XDG_CONFIG_HOME/arana/state.json}. Nothing here is needed to
 * read or run a {@code .http} file: the files carry everything that matters, so Editora sees the same requests.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class AppState {
    public String lastFolder;
    public List<String> recentFolders = new ArrayList<>();
    public boolean darkMode = true;
    /** The environment chosen per .http file (absolute path → name; "" for none), as Editora keeps it per file. */
    public Map<String, String> environments = new LinkedHashMap<>();
    /** Folders whose secrets ($env, $dotenv) and scripts may be used without asking. */
    public List<String> trustedFolders = new ArrayList<>();
    public String nodePath = "";
    /** How long a JavaScript handler or pre-request script may run, in seconds (Editora's default: 10). */
    public int scriptTimeoutSeconds = 10;
    /** Keep response history in Editora's files, so both apps show the same history and environment choice. */
    public boolean shareHistoryWithEditora = true;
    /** Size of the monospaced text (URL, bodies, responses). */
    public double codeFontSize = 13;
    public boolean wrapResponse = false;
    public boolean lineNumbers = true;
    public double windowWidth = 1360;
    public double windowHeight = 860;
    public double sidebarDivider = 0.2;
    public double editorDivider = 0.52;
    public String lastRequestFile;
    public int lastRequestIndex = -1;

    /** The most environment choices kept; the oldest is dropped past it (PERF-11). */
    public static final int MAX_ENVIRONMENT_CHOICES = 500;
    /** The most trusted folders kept; the oldest is dropped past it (PERF-11). */
    public static final int MAX_TRUSTED_FOLDERS = 200;
    /** The most recent folders kept. */
    public static final int MAX_RECENT_FOLDERS = 10;

    private final transient AtomicBoolean saveQueued = new AtomicBoolean();

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public static Path configDir() {
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path base = xdg != null && !xdg.isBlank() ? Path.of(xdg) : Path.of(System.getProperty("user.home"), ".config");
        return base.resolve("arana");
    }

    private static Path file() {
        return configDir().resolve("state.json");
    }

    public static AppState load() {
        try {
            if (Files.isRegularFile(file())) {
                return MAPPER.readValue(file().toFile(), AppState.class);
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("arana: ignoring unreadable " + file() + ": " + e.getMessage());
        }
        return new AppState();
    }

    /**
     * Saves on the background thread (PERF-01). Calls that come while a save is queued add nothing: the one queued
     * writes the latest state when it runs.
     */
    public void saveSoon() {
        if (saveQueued.compareAndSet(false, true)) {
            Io.run(() -> {
                saveQueued.set(false);
                save();
            });
        }
    }

    /** Writes now, on the calling thread: only the quit method's last save may call this on the FX thread. */
    public synchronized void save() {
        try {
            Files.createDirectories(configDir());
            Path tmp = file().resolveSibling("state.json.tmp");
            MAPPER.writeValue(tmp.toFile(), this);
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("arana: could not save " + file() + ": " + e.getMessage());
        }
    }

    public void rememberFolder(Path folder) {
        String s = folder.toAbsolutePath().normalize().toString();
        lastFolder = s;
        recentFolders.remove(s);
        recentFolders.addFirst(s);
        while (recentFolders.size() > MAX_RECENT_FOLDERS) {
            recentFolders.removeLast();
        }
    }

    public boolean isTrusted(Path path) {
        Path p = path.toAbsolutePath().normalize();
        return trustedFolders.stream().map(Path::of).anyMatch(p::startsWith);
    }

    public void trust(Path folder) {
        String s = folder.toAbsolutePath().normalize().toString();
        if (!trustedFolders.contains(s)) {
            trustedFolders.add(s);
        }
        while (trustedFolders.size() > MAX_TRUSTED_FOLDERS) {
            trustedFolders.removeFirst();
        }
    }

    /** Remembers {@code env} for {@code file}, as the newest choice; the oldest is dropped past the cap. */
    public void chooseEnvironment(String file, String env) {
        environments.remove(file);
        environments.put(file, env);
        var it = environments.keySet().iterator();
        while (environments.size() > MAX_ENVIRONMENT_CHOICES && it.hasNext()) {
            it.next();
            it.remove();
        }
    }
}
