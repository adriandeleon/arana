package app.arana.keys;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * A bundled keymap (KBD-09), a JSON resource {@code keymaps/<id>.json}: {@code {"name": "CUA", "notation": "cua",
 * "bindings": {"request.send": "Ctrl+Enter"}}}. A command takes one chord or a list: the first is the one menus show,
 * the rest also run it. A keymap may have a macOS variant, {@code <id>.mac.json}, where Cmd takes Ctrl's place and
 * the chords macOS keeps for itself are moved (KBD-21); on a Mac it loads in place of the plain file. After the
 * Pauta app template's {@code command/Keymap}.
 *
 * @param emacs whether labels use Emacs notation ({@code C-x}) rather than CUA ({@code Ctrl+X})
 */
public record Keymap(String id, String name, boolean emacs, Map<String, List<String>> bindings) {

    /** The bundled keymaps, in picker order. CUA is the default. */
    public static final List<String> PRESETS = List.of("cua", "emacs", "intellij", "vscode", "sublime");

    public static final String DEFAULT = "cua";

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Each keymap parsed once: a keymap change on the FX thread parses no JSON again (PERF-01). */
    private static final Map<String, Keymap> LOADED = new ConcurrentHashMap<>();

    /** Loads bundled keymap {@code id} for this OS; an unknown id loads the default. */
    public static Keymap load(String id) {
        return load(id, app.arana.Os.isMac());
    }

    /** Loads bundled keymap {@code id}, its {@code .mac.json} variant when {@code mac} and there is one. */
    public static Keymap load(String id, boolean mac) {
        String chosen = PRESETS.contains(id) ? id : DEFAULT;
        return LOADED.computeIfAbsent(chosen + (mac ? ".mac" : ""), key -> read(chosen, mac));
    }

    /** Whether bundled keymap {@code id} has a macOS variant. */
    public static boolean hasMacVariant(String id) {
        return Keymap.class.getResource("/app/arana/keymaps/" + id + ".mac.json") != null;
    }

    private static Keymap read(String chosen, boolean mac) {
        String base = "/app/arana/keymaps/" + chosen;
        String resource = mac && hasMacVariant(chosen) ? base + ".mac.json" : base + ".json";
        try (InputStream in = Keymap.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("missing keymap resource " + resource);
            }
            JsonNode tree = JSON.readTree(in);
            Map<String, List<String>> bindings = new LinkedHashMap<>();
            tree.path("bindings").properties().forEach(e -> {
                List<String> chords = new ArrayList<>();
                if (e.getValue().isArray()) {
                    e.getValue().forEach(v -> chords.add(v.asText()));
                } else {
                    chords.add(e.getValue().asText());
                }
                bindings.put(e.getKey(), List.copyOf(chords));
            });
            return new Keymap(
                    chosen,
                    tree.path("name").asText(chosen),
                    "emacs".equals(tree.path("notation").asText()),
                    Collections.unmodifiableMap(bindings));
        } catch (IOException e) {
            throw new IllegalStateException("cannot read keymap " + chosen, e);
        }
    }
}
