package app.arana.run;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import app.arana.AppInfo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Export and Import Configuration (SET-12), after the Pauta app template's {@code ConfigExporter} and
 * {@code ConfigImport}. Export writes the config folder's files to a timestamped {@code .zip}: {@code settings.json},
 * {@code session.json} and
 * anything else kept there, but not the session logs, backups, the cache or the response history, which are data
 * rather than configuration. Import reads such a zip and gives back the settings in it, already migrated, for the
 * window to copy the parts the user keeps ticked into the running app.
 *
 * <p>A zip is refused before anything changes when it is not a zip, has neither {@code settings.json} nor (from before
 * the split, SET-08) {@code state.json} at its root, names a
 * path outside the folder, holds an entry or a total over the limits below or more entries than an export ever would,
 * or was written by a newer Arana. Sizes are counted while the entries are inflated, not taken from the zip's headers
 * (PERF-12). What is this computer's own (the window's size and place, the last request open, the last update check)
 * is never imported. No JavaFX: it runs off the FX thread.
 */
public final class ConfigBackup {

    /** What every export has at its root: the settings (SET-08). An export from before the split has {@link #LEGACY}. */
    public static final String STATE = AppState.SETTINGS_FILE;

    static final String LEGACY = AppState.LEGACY_FILE;

    /** Largest single file taken from a zip. */
    public static final long MAX_ENTRY_BYTES = 4L * 1024 * 1024;
    /** Largest total taken from a zip. */
    public static final long MAX_TOTAL_BYTES = 32L * 1024 * 1024;
    /** Most entries an import looks at. */
    public static final int MAX_ENTRIES = 1_000;

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** What an import can take, in the order the question lists it. */
    public enum Part {
        /** Theme, font size, line wrap and numbers, Node.js, script timeout, history sharing, update checks. */
        PREFERENCES(
                "Preferences",
                "Theme, zoom, keymap and shortcuts, code font size, the response view, Node.js, scripts, history, updates"),
        /** The recent folders and the environment chosen for each file. */
        RECENT("Recent folders", "The folders opened lately and the environment chosen for each .http file"),
        /** The folders whose secrets and scripts are used without asking. */
        TRUSTED("Trusted folders", "Folders whose secrets and scripts are used without asking");

        private final String title;
        private final String detail;

        Part(String title, String detail) {
            this.title = title;
            this.detail = detail;
        }

        public String title() {
            return title;
        }

        public String detail() {
            return detail;
        }
    }

    /** Why a zip is not imported; the message names the reason. */
    public static final class Refused extends IOException {
        public enum Reason {
            NOT_A_ZIP,
            NOT_AN_EXPORT,
            UNSAFE_PATH,
            TOO_LARGE,
            NEWER_VERSION
        }

        private final Reason reason;

        Refused(Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }

    /** A zip that passed every check: the settings in it, and the parts it holds. */
    public record Scan(AppState state, Set<Part> available) {}

    private ConfigBackup() {}

    /** The suggested file name: {@code arana-config-<timestamp>.zip}. */
    public static String defaultName(LocalDateTime now) {
        return AppInfo.NAME.toLowerCase(java.util.Locale.ROOT) + "-config-" + STAMP.format(now) + ".zip";
    }

    /** Whether a path relative to the config folder belongs in an export. */
    static boolean exported(Path relative) {
        String first = relative.getName(0).toString();
        String name = relative.getFileName().toString();
        return !first.equals("cache")
                && !first.equals("http-history")
                && !name.endsWith(".log")
                && !name.endsWith(".bak")
                && !name.endsWith(".tmp")
                && !name.endsWith(".lock")
                && !name.endsWith(".sock"); // the running app's hand-off endpoint
    }

    /** Writes the config folder {@code dir} to {@code zip}; returns how many files went in. Blocking. */
    public static int export(Path dir, Path zip) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(p -> exported(dir.relativize(p)))
                    .sorted()
                    .toList();
        }
        Path temp = Files.createTempFile(zip.toAbsolutePath().getParent(), "arana-config", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp);
                    ZipOutputStream zipOut = new ZipOutputStream(out)) {
                for (Path file : files) {
                    zipOut.putNextEntry(
                            new ZipEntry(dir.relativize(file).toString().replace('\\', '/')));
                    Files.copy(file, zipOut);
                    zipOut.closeEntry();
                }
            }
            Files.move(temp, zip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        return files.size();
    }

    /** Reads and checks {@code zip}; nothing changes. Blocking. */
    public static Scan read(Path zip) throws IOException {
        byte[] state = null;
        byte[] session = null;
        byte[] legacy = null;
        long total = 0;
        int entries = 0;
        try (InputStream in = Files.newInputStream(zip);
                ZipInputStream zipIn = new ZipInputStream(in)) {
            for (ZipEntry entry; (entry = zipIn.getNextEntry()) != null; ) {
                if (++entries > MAX_ENTRIES) {
                    throw new Refused(Refused.Reason.TOO_LARGE, "It holds more than " + MAX_ENTRIES + " files.");
                }
                String name = entry.getName();
                if (!safe(name)) {
                    throw new Refused(Refused.Reason.UNSAFE_PATH, "It names a file outside the folder: " + name);
                }
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] bytes = inflate(zipIn, name);
                total += bytes.length;
                if (total > MAX_TOTAL_BYTES) {
                    throw new Refused(Refused.Reason.TOO_LARGE, "It is larger than an export can be.");
                }
                if (name.equals(STATE)) {
                    state = bytes;
                } else if (name.equals(AppState.SESSION_FILE)) {
                    session = bytes;
                } else if (name.equals(LEGACY)) {
                    legacy = bytes;
                }
            }
        } catch (ZipException e) {
            throw new Refused(Refused.Reason.NOT_A_ZIP, "It is not a .zip file.");
        }
        if (entries == 0 && state == null && legacy == null) {
            throw new Refused(Refused.Reason.NOT_A_ZIP, "It is not a .zip file, or it is empty.");
        }
        if (state == null && legacy == null) {
            throw new Refused(Refused.Reason.NOT_AN_EXPORT, "It has no " + STATE + ": it is not an Arana export.");
        }
        ObjectNode node;
        if (state != null) {
            // The settings, and the session's recent folders and environment choices over them (SET-08).
            node = object(state, STATE);
            if (session != null) {
                ObjectNode fromSession = object(session, AppState.SESSION_FILE);
                fromSession.properties().forEach(e -> {
                    if (AppState.SESSION_KEYS.contains(e.getKey())) {
                        node.set(e.getKey(), e.getValue());
                    }
                });
            }
        } else {
            byte[] old = java.util.Objects.requireNonNull(legacy); // one of the two, as checked above
            node = object(old, LEGACY);
        }
        AppState read;
        try {
            read = AppState.fromTree(node);
        } catch (IOException e) {
            throw new Refused(Refused.Reason.NOT_AN_EXPORT, "Its settings can't be read.");
        }
        if (read == null) {
            throw new Refused(
                    Refused.Reason.NEWER_VERSION,
                    "A newer " + AppInfo.NAME + " wrote it (settings version "
                            + node.path("schemaVersion").asInt() + ").");
        }
        Set<Part> parts = EnumSet.noneOf(Part.class);
        for (Iterator<String> it = node.fieldNames(); it.hasNext(); ) {
            Part part = partOf(it.next());
            if (part != null) {
                parts.add(part);
            }
        }
        return new Scan(read, parts);
    }

    /** The JSON object {@code bytes} hold, or why this is not an export. */
    private static ObjectNode object(byte[] bytes, String name) throws Refused {
        JsonNode tree;
        try {
            tree = MAPPER.readTree(bytes);
        } catch (IOException e) {
            throw new Refused(Refused.Reason.NOT_AN_EXPORT, "Its " + name + " can't be read.");
        }
        if (!(tree instanceof ObjectNode node)) {
            throw new Refused(Refused.Reason.NOT_AN_EXPORT, "Its " + name + " can't be read.");
        }
        return node;
    }

    /** The part a settings key belongs to, or null for this computer's own state. */
    static @org.jspecify.annotations.Nullable Part partOf(String key) {
        return switch (key) {
            case "theme",
                    "darkMode",
                    "uiZoom",
                    "showStatusBar",
                    "titleBarMenus",
                    "language",
                    "keymap",
                    "keybindings",
                    "codeFontSize",
                    "wrapResponse",
                    "lineNumbers",
                    "nodePath",
                    "scriptTimeoutSeconds",
                    "shareHistoryWithEditora",
                    "checkForUpdates" -> Part.PREFERENCES;
            case "recentFolders", "environments" -> Part.RECENT;
            case "trustedFolders" -> Part.TRUSTED;
            default -> null;
        };
    }

    /** Copies the ticked {@code parts} of {@code from} into {@code into}; everything else stays as it is. */
    public static void apply(AppState from, AppState into, Set<Part> parts) {
        if (parts.contains(Part.PREFERENCES)) {
            into.theme = from.theme;
            into.uiZoom = from.uiZoom;
            into.showStatusBar = from.showStatusBar;
            into.titleBarMenus = from.titleBarMenus;
            into.language = from.language;
            into.keymap = from.keymap;
            into.keybindings = new java.util.LinkedHashMap<>(from.keybindings);
            into.codeFontSize = from.codeFontSize;
            into.wrapResponse = from.wrapResponse;
            into.lineNumbers = from.lineNumbers;
            into.nodePath = from.nodePath;
            into.scriptTimeoutSeconds = from.scriptTimeoutSeconds;
            into.shareHistoryWithEditora = from.shareHistoryWithEditora;
            into.checkForUpdates = from.checkForUpdates;
        }
        if (parts.contains(Part.RECENT)) {
            into.recentFolders = new ArrayList<>(from.recentFolders);
            into.environments = new java.util.LinkedHashMap<>(from.environments);
        }
        if (parts.contains(Part.TRUSTED)) {
            into.trustedFolders = new ArrayList<>(from.trustedFolders);
        }
    }

    /** A relative path inside the folder: no {@code ..}, no absolute or drive path, no backslash. */
    static boolean safe(String name) {
        if (name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains(":")) {
            return false;
        }
        for (String segment : name.split("/")) {
            if (segment.equals("..")) {
                return false;
            }
        }
        return true;
    }

    private static byte[] inflate(InputStream in, String name) throws IOException {
        var out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long size = 0;
        for (int n; (n = in.read(buffer)) > 0; ) {
            size += n;
            if (size > MAX_ENTRY_BYTES) {
                throw new Refused(Refused.Reason.TOO_LARGE, "Its " + name + " is larger than an export's can be.");
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
