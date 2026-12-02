package app.arana.run;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import app.arana.config.ConfigDir;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * What Arana remembers between runs, in the config folder ({@code ~/.arana}, SET-07), in two files (SET-08):
 * {@code settings.json} holds what the user chooses in Settings, and {@code session.json} where the window was and
 * what was open ({@link #SESSION_KEYS}). One object holds both in memory. Nothing here is needed to read or run a
 * {@code .http} file: the files carry everything that matters, so Editora sees the same requests. Before the split
 * both lived in {@code state.json}, which the first run after it divides and keeps as {@code state.json.split.bak}.
 *
 * <p>Each file carries a schema version with a migration step per version (SET-09). A file from a newer Arana is kept
 * as {@code <file>.v<n>.bak} and its part loads its defaults (SET-10); one that can't be decoded is kept as
 * {@code <file>.corrupt.bak} likewise; every value is clamped to its range when read (SET-11).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class AppState {
    /** The schema this build writes; {@link #MIGRATIONS} has one step per older version. */
    public static final int SCHEMA_VERSION = 2;

    /** What the user chose in Settings (SET-08). */
    public static final String SETTINGS_FILE = "settings.json";
    /** Where the window was and what was open (SET-08). */
    public static final String SESSION_FILE = "session.json";
    /** Both, in one file, before the split. */
    public static final String LEGACY_FILE = "state.json";

    /** The keys {@link #SESSION_FILE} holds; every other key is a setting. */
    public static final java.util.Set<String> SESSION_KEYS = java.util.Set.of(
            "lastFolder",
            "recentFolders",
            "environments",
            "lastUpdateCheck",
            "windowWidth",
            "windowHeight",
            "windowPlaced",
            "windowX",
            "windowY",
            "windowMaximized",
            "sidebarDivider",
            "editorDivider",
            "sidebarVisible",
            "lastRequestFile",
            "lastRequestIndex");

    /**
     * Step {@code i} turns a version-{@code i} file into version {@code i + 1}. Version 0 is every file written
     * before the field existed: the same shape, so its step is the identity. Version 1 kept the theme as
     * {@code darkMode}; version 2 keeps it as {@link #theme}, which can also follow the system (ICON-16).
     */
    static final List<UnaryOperator<ObjectNode>> MIGRATIONS = List.of(UnaryOperator.identity(), node -> {
        if (node.has("darkMode")) {
            node.put("theme", node.path("darkMode").asBoolean(true) ? AppState.THEME_DARK : AppState.THEME_LIGHT);
            node.remove("darkMode");
        }
        return node;
    });

    /** The theme follows the system's light or dark mode, and changes with it (ICON-16). */
    public static final String THEME_SYSTEM = "system";

    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";
    /** Black ground, white ink (ACC-09); also what Windows' high-contrast mode turns on while it lasts. */
    public static final String THEME_HIGH_CONTRAST = "high-contrast";

    public int schemaVersion = SCHEMA_VERSION;
    public @Nullable String lastFolder;
    public List<String> recentFolders = new ArrayList<>();
    /** The themes, in the order Settings and the palette offer them. */
    public static final java.util.List<String> THEMES =
            java.util.List.of(THEME_SYSTEM, THEME_LIGHT, THEME_DARK, THEME_HIGH_CONTRAST);

    /** One of {@link #THEMES}. */
    public String theme = THEME_SYSTEM;
    /** The UI zoom, in percent: the whole interface at once (WIN-12). */
    public int uiZoom = DEFAULT_UI_ZOOM;
    /** Whether the status bar shows (WIN-01). */
    public boolean showStatusBar = true;
    /** Whether the menus sit in the title bar on Windows and Linux (WIN-03); read at start-up. */
    public boolean titleBarMenus = true;
    /** The language the menus are in, a code such as {@code es}; "" follows the system's (INTL-14). */
    public String language = "";
    /** The bundled keymap the chords come from, one of {@code Keymap.PRESETS} (KBD-09, KBD-10). */
    public String keymap = "cua";
    /** The user's own bindings, command id → chord, on top of the keymap; "" unbinds (KBD-11). */
    public Map<String, String> keybindings = new LinkedHashMap<>();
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
    public double codeFontSize = DEFAULT_CODE_FONT;

    /** Look for a newer release once a day, a few seconds after start (DIAG-05, DIAG-10). */
    public boolean checkForUpdates = true;
    /** When the update check last ran, in epoch milliseconds; 0 for never. */
    public long lastUpdateCheck;

    public boolean wrapResponse = false;
    public boolean lineNumbers = true;
    public double windowWidth = 1360;
    public double windowHeight = 860;
    /** Where the window was (WIN-08): {@link #windowX} and {@link #windowY} count once it has been placed. */
    public boolean windowPlaced;

    public double windowX;
    public double windowY;
    public boolean windowMaximized;
    public double sidebarDivider = 0.2;
    public double editorDivider = 0.52;
    /** Whether the sidebar was shown (TABS-15). */
    public boolean sidebarVisible = true;

    public @Nullable String lastRequestFile;
    public int lastRequestIndex = -1;

    /** The most environment choices kept; the oldest is dropped past it (PERF-11). */
    public static final int MAX_ENVIRONMENT_CHOICES = 500;
    /** The most trusted folders kept; the oldest is dropped past it (PERF-11). */
    public static final int MAX_TRUSTED_FOLDERS = 200;
    /** The most recent folders kept. */
    public static final int MAX_RECENT_FOLDERS = 10;

    private final transient AtomicBoolean saveQueued = new AtomicBoolean();

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final Logger LOG = Logger.getLogger(AppState.class.getName());

    private static volatile @Nullable Path configDir;

    /** Uses {@code dir} as the config folder for the rest of the run (set once, by {@code Main}). */
    public static void useConfigDir(Path dir) {
        configDir = dir;
    }

    /** The config folder: the one {@code Main} chose, else the default resolution (SET-07). */
    public static Path configDir() {
        Path dir = configDir;
        return dir != null ? dir : ConfigDir.resolve(null, false);
    }

    public static AppState load() {
        return loadDir(configDir(), true);
    }

    /**
     * Reads the two files in {@code dir}, the settings first and the session's keys over them. With
     * {@code sideEffects}, a damaged or newer file is set aside as a backup, and a {@code state.json} from before the
     * split is divided into the two and set aside; without, as {@code --report} reads, nothing in {@code dir} moves.
     */
    public static AppState loadDir(Path dir, boolean sideEffects) {
        Path settings = dir.resolve(SETTINGS_FILE);
        Path session = dir.resolve(SESSION_FILE);
        Path legacy = dir.resolve(LEGACY_FILE);
        if (!Files.exists(settings) && !Files.exists(session) && Files.isRegularFile(legacy)) {
            if (!sideEffects) {
                return peekFile(legacy);
            }
            AppState split = load(legacy);
            split.saveTo(dir);
            try {
                Files.move(legacy, dir.resolve(LEGACY_FILE + ".split.bak"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Could not set " + legacy + " aside after dividing it", e);
            }
            return split;
        }
        ObjectNode merged = MAPPER.createObjectNode();
        ObjectNode fromSettings = part(settings, sideEffects);
        ObjectNode fromSession = part(session, sideEffects);
        if (fromSettings != null) {
            fromSettings.properties().forEach(e -> {
                if (!SESSION_KEYS.contains(e.getKey())) {
                    merged.set(e.getKey(), e.getValue());
                }
            });
        }
        if (fromSession != null) {
            fromSession.properties().forEach(e -> {
                if (SESSION_KEYS.contains(e.getKey())) {
                    merged.set(e.getKey(), e.getValue());
                }
            });
        }
        try {
            return MAPPER.treeToValue(merged, AppState.class).clamped();
        } catch (IOException | RuntimeException e) {
            return new AppState();
        }
    }

    /**
     * One file's tree at this build's schema, or null when it is missing, damaged or newer; with {@code backUp}, the
     * last two are kept beside it first.
     */
    private static @Nullable ObjectNode part(Path file, boolean backUp) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        JsonNode tree;
        try {
            tree = MAPPER.readTree(file.toFile());
        } catch (IOException | RuntimeException e) {
            if (backUp) {
                backUp(file, "corrupt", e);
            }
            return null;
        }
        if (!(tree instanceof ObjectNode node)) {
            if (backUp) {
                backUp(file, "corrupt", null);
            }
            return null;
        }
        int version = node.path("schemaVersion").asInt(0);
        if (version > SCHEMA_VERSION) {
            if (backUp) {
                backUp(file, "v" + version, null);
            }
            return null;
        }
        for (int v = Math.max(0, version); v < SCHEMA_VERSION; v++) {
            node = MIGRATIONS.get(v).apply(node);
            node.put("schemaVersion", v + 1);
        }
        return node;
    }

    /** Reads {@code file}; a missing, newer or damaged one gives defaults and never stops the app starting. */
    static AppState load(Path file) {
        if (!Files.isRegularFile(file)) {
            return new AppState();
        }
        JsonNode tree;
        try {
            tree = MAPPER.readTree(file.toFile());
        } catch (IOException | RuntimeException e) {
            return backUp(file, "corrupt", e);
        }
        if (!(tree instanceof ObjectNode node)) {
            return backUp(file, "corrupt", null);
        }
        int version = node.path("schemaVersion").asInt(0);
        if (version > SCHEMA_VERSION) {
            return backUp(file, "v" + version, null);
        }
        for (int v = Math.max(0, version); v < SCHEMA_VERSION; v++) {
            node = MIGRATIONS.get(v).apply(node);
            node.put("schemaVersion", v + 1);
        }
        try {
            return MAPPER.treeToValue(node, AppState.class).clamped();
        } catch (IOException | RuntimeException e) {
            return backUp(file, "corrupt", e);
        }
    }

    /**
     * Reads the state in {@code dir} for a look only, as {@code --report} does: a missing, newer or damaged file gives
     * the defaults and, unlike {@link #load()}, is left where it is.
     */
    public static AppState peek(Path dir) {
        return loadDir(dir, false);
    }

    /** One whole state file, read for a look only: defaults when it is missing, newer or damaged. */
    private static AppState peekFile(Path file) {
        try {
            if (!Files.isRegularFile(file)
                    || !(MAPPER.readTree(file.toFile()) instanceof ObjectNode node)
                    || node.path("schemaVersion").asInt(0) > SCHEMA_VERSION) {
                return new AppState();
            }
            for (int v = Math.max(0, node.path("schemaVersion").asInt(0)); v < SCHEMA_VERSION; v++) {
                node = MIGRATIONS.get(v).apply(node);
                node.put("schemaVersion", v + 1);
            }
            return MAPPER.treeToValue(node, AppState.class).clamped();
        } catch (IOException | RuntimeException e) {
            return new AppState();
        }
    }

    /**
     * A {@code state.json} tree from elsewhere, as an import reads it: migrated to this build's schema and clamped.
     * Null when a newer Arana wrote it; an exception when it is not a state at all.
     */
    static @Nullable AppState fromTree(ObjectNode tree) throws IOException {
        ObjectNode node = tree.deepCopy();
        int version = node.path("schemaVersion").asInt(0);
        if (version > SCHEMA_VERSION) {
            return null;
        }
        for (int v = Math.max(0, version); v < SCHEMA_VERSION; v++) {
            node = MIGRATIONS.get(v).apply(node);
            node.put("schemaVersion", v + 1);
        }
        try {
            return MAPPER.treeToValue(node, AppState.class).clamped();
        } catch (RuntimeException e) {
            throw new IOException("not a settings file", e);
        }
    }

    /** Keeps {@code file} as {@code <name>.<tag>.bak} beside it, and gives defaults. */
    private static AppState backUp(Path file, String tag, @Nullable Exception why) {
        Path backup = file.resolveSibling(file.getFileName() + "." + tag + ".bak");
        try {
            Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
            LOG.log(Level.WARNING, "Kept " + file + " as " + backup + " and loaded the defaults", why);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not back up " + file, e);
        }
        return new AppState();
    }

    /** Every value in its range (SET-11): what an older build, a hand edit or a damaged file may have put there. */
    AppState clamped() {
        var defaults = new AppState();
        schemaVersion = SCHEMA_VERSION;
        recentFolders = recentFolders == null ? new ArrayList<>() : new ArrayList<>(recentFolders);
        recentFolders.removeIf(java.util.Objects::isNull);
        while (recentFolders.size() > MAX_RECENT_FOLDERS) {
            recentFolders.removeLast();
        }
        trustedFolders = trustedFolders == null ? new ArrayList<>() : new ArrayList<>(trustedFolders);
        trustedFolders.removeIf(java.util.Objects::isNull);
        while (trustedFolders.size() > MAX_TRUSTED_FOLDERS) {
            trustedFolders.removeFirst();
        }
        environments = environments == null ? new LinkedHashMap<>() : new LinkedHashMap<>(environments);
        environments.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        var it = environments.keySet().iterator();
        while (environments.size() > MAX_ENVIRONMENT_CHOICES && it.hasNext()) {
            it.next();
            it.remove();
        }
        if (nodePath == null) {
            nodePath = "";
        }
        scriptTimeoutSeconds = clamp(scriptTimeoutSeconds, MIN_SCRIPT_TIMEOUT, MAX_SCRIPT_TIMEOUT);
        codeFontSize = clamp(codeFontSize, MIN_CODE_FONT, MAX_CODE_FONT, defaults.codeFontSize);
        windowWidth = clamp(windowWidth, 400, 20_000, defaults.windowWidth);
        windowHeight = clamp(windowHeight, 300, 20_000, defaults.windowHeight);
        sidebarDivider = clamp(sidebarDivider, 0.05, 0.9, defaults.sidebarDivider);
        editorDivider = clamp(editorDivider, 0.1, 0.9, defaults.editorDivider);
        lastRequestIndex = Math.max(-1, lastRequestIndex);
        lastUpdateCheck = Math.max(0, lastUpdateCheck);
        uiZoom = clampUiZoom(uiZoom);
        if (language == null) {
            language = "";
        }
        if (!app.arana.keys.Keymap.PRESETS.contains(keymap)) {
            keymap = app.arana.keys.Keymap.DEFAULT;
        }
        keybindings = keybindings == null ? new LinkedHashMap<>() : new LinkedHashMap<>(keybindings);
        keybindings.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        if (!THEMES.contains(theme)) {
            theme = THEME_SYSTEM; // an unknown or missing value follows the system
        }
        return this;
    }

    /** The script timeout's range, in seconds; the Settings window offers the same. */
    public static final int MIN_SCRIPT_TIMEOUT = 1;

    public static final int MAX_SCRIPT_TIMEOUT = 600;
    /** The UI zoom's range and step, in percent. */
    public static final int DEFAULT_UI_ZOOM = 100;

    public static final int MIN_UI_ZOOM = 80;
    public static final int MAX_UI_ZOOM = 200;
    public static final int UI_ZOOM_STEP = 10;

    /** {@code percent} within the UI zoom's range. */
    public static int clampUiZoom(int percent) {
        return clamp(percent, MIN_UI_ZOOM, MAX_UI_ZOOM);
    }

    /** The code font size's range, in pixels; the Settings window offers the same. */
    public static final double MIN_CODE_FONT = 9;

    public static final double MAX_CODE_FONT = 24;
    /** The code font size a reset goes back to (WIN-09). */
    public static final double DEFAULT_CODE_FONT = 13;

    static int clamp(int v, int min, int max) {
        return Math.min(max, Math.max(min, v));
    }

    /** {@code v} within [min, max]; a value that is no number at all falls back to {@code fallback}. */
    static double clamp(double v, double min, double max, double fallback) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return fallback;
        }
        return Math.min(max, Math.max(min, v));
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
        saveTo(configDir());
    }

    /** Writes the settings and the session into {@code dir}, each its own file (SET-08), each replaced whole. */
    public synchronized void saveTo(Path dir) {
        ObjectNode all = MAPPER.valueToTree(this);
        ObjectNode settings = MAPPER.createObjectNode().put("schemaVersion", SCHEMA_VERSION);
        ObjectNode session = MAPPER.createObjectNode().put("schemaVersion", SCHEMA_VERSION);
        all.properties().forEach(e -> {
            if (!e.getKey().equals("schemaVersion")) {
                (SESSION_KEYS.contains(e.getKey()) ? session : settings).set(e.getKey(), e.getValue());
            }
        });
        write(dir, SETTINGS_FILE, settings);
        write(dir, SESSION_FILE, session);
    }

    private static void write(Path dir, String name, ObjectNode tree) {
        Path file = dir.resolve(name);
        try {
            Files.createDirectories(dir);
            Path tmp = file.resolveSibling(name + ".tmp");
            MAPPER.writeValue(tmp.toFile(), tree);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not save " + file, e);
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
