package app.arana.keys;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/**
 * The bindings in effect (KBD-11), the one place the layers are applied, in order: the base keymap, then the user's
 * own bindings on top. The user has the last word: a user binding takes its keys from whatever the keymap gave them
 * to, and the dropped binding is listed in {@link #conflicts}; a blank user binding unbinds the command. Within the
 * keymap a chord may run several commands (Esc cancels a send, else goes back to Run All): the first that can run
 * wins. An app without plugins has no plugin layer. Pure: rebuilt whenever a layer changes.
 */
public final class Keybindings {

    private final Keymap keymap;
    private final boolean mac;
    /** Each command's chords; the first is the one menus show. */
    private final Map<String, List<List<KeyStroke>>> byCommand = new LinkedHashMap<>();
    /** Each chord's commands, in the order to try them. */
    private final Map<List<KeyStroke>, List<String>> bySequence = new HashMap<>();

    private final Set<List<KeyStroke>> userOwned = new HashSet<>();
    private final Set<List<KeyStroke>> prefixes = new HashSet<>();
    private final Map<String, String> conflicts = new LinkedHashMap<>();

    public Keybindings(Keymap keymap, Map<String, String> user, boolean mac) {
        this.keymap = keymap;
        this.mac = mac;
        // Layer 2, the user's bindings, first, in id order: their keys are theirs, whatever the keymap says.
        new TreeMap<>(user).forEach((id, text) -> {
            if (!text.isBlank()) {
                bind(id, text, true);
            }
        });
        // Layer 1, the keymap, in its file's order, for every command the user didn't rebind.
        keymap.bindings().forEach((id, chords) -> {
            if (!user.containsKey(id)) {
                chords.forEach(text -> bind(id, text, false));
            }
        });
    }

    private void bind(String id, String text, boolean byUser) {
        List<KeyStroke> parsed = KeyStroke.parseSequence(text);
        if (parsed == null) {
            return;
        }
        List<KeyStroke> sequence = parsed.stream().map(s -> s.resolve(mac)).toList();
        if (!byUser && userOwned.contains(sequence)) {
            String owner = owner(sequence);
            conflicts.put(id, owner == null ? "" : owner); // the user gave these keys to another command
            return;
        }
        if (byUser) {
            userOwned.add(sequence);
        }
        bySequence.computeIfAbsent(sequence, k -> new ArrayList<>()).add(id);
        byCommand.computeIfAbsent(id, k -> new ArrayList<>()).add(sequence);
        for (int i = 1; i < sequence.size(); i++) {
            prefixes.add(sequence.subList(0, i));
        }
    }

    public Keymap keymap() {
        return keymap;
    }

    /** The commands bound to exactly this sequence, in the order to try them; empty when none. */
    public List<String> commandsFor(List<KeyStroke> sequence) {
        return List.copyOf(bySequence.getOrDefault(sequence, List.of()));
    }

    /** Whether {@code stroke}, on its own, is one of {@code commandId}'s chords: the palette's line moves (PAL-06). */
    public boolean binds(String commandId, KeyStroke stroke) {
        return byCommand.getOrDefault(commandId, List.of()).contains(List.of(stroke));
    }

    /** Whether {@code stroke} runs nothing and starts nothing longer: free for the palette's help key (PAL-08). */
    public boolean isFree(KeyStroke stroke) {
        List<KeyStroke> sequence = List.of(stroke);
        return !bySequence.containsKey(sequence) && !prefixes.contains(sequence);
    }

    /**
     * What can follow {@code prefix} (KBD-14): each next key's label, in the keymap's notation, with the commands the
     * whole sequence runs, in the order they were bound. A key that only starts a longer sequence shows with no
     * commands.
     */
    public Map<String, List<String>> continuations(List<KeyStroke> prefix) {
        Map<String, List<String>> out = new TreeMap<>(); // by key, so the hint reads the same every time
        for (var entry : bySequence.entrySet()) {
            List<KeyStroke> sequence = entry.getKey();
            if (sequence.size() > prefix.size()
                    && sequence.subList(0, prefix.size()).equals(prefix)) {
                List<KeyStroke> rest = sequence.subList(prefix.size(), sequence.size());
                out.computeIfAbsent(label(rest), k -> new ArrayList<>()).addAll(entry.getValue());
            }
        }
        return out;
    }

    /** Whether this sequence starts a longer binding ({@code C-x} before {@code C-x C-s}). */
    public boolean isPrefix(List<KeyStroke> sequence) {
        return prefixes.contains(sequence);
    }

    /** The label of a command's first chord in the keymap's notation, or empty when it has none. */
    public String label(String commandId) {
        List<List<KeyStroke>> chords = byCommand.get(commandId);
        return chords == null || chords.isEmpty() ? "" : KeyStroke.label(chords.getFirst(), keymap.emacs(), mac);
    }

    /** A sequence's label in the keymap's notation. */
    public String label(List<KeyStroke> sequence) {
        return KeyStroke.label(sequence, keymap.emacs(), mac);
    }

    /** Commands whose keymap binding was dropped because the user gave its keys to another command. */
    public Map<String, String> conflicts() {
        return Map.copyOf(conflicts);
    }

    /** The commands bound by this keymap or the user, for the tests. */
    public Set<String> boundCommands() {
        return Set.copyOf(byCommand.keySet());
    }

    /** Whether {@code sequence} runs nothing yet, so a user binding can take it without a conflict. */
    public @Nullable String owner(List<KeyStroke> sequence) {
        List<String> ids = bySequence.get(sequence);
        return ids == null || ids.isEmpty() ? null : ids.getFirst();
    }
}
