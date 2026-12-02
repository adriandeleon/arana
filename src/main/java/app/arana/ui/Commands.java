package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;

import app.arana.i18n.Catalog;
import app.arana.keys.KeyStroke;
import app.arana.keys.Keybindings;
import app.arana.keys.Keymap;

/**
 * Every action Arana has. The palette lists them; one scene-wide key filter runs them, so a shortcut works wherever
 * focus is (a text field included) and nothing needs the mouse. A command's chords come from the keymap in effect,
 * with the user's own bindings on top ({@link Keybindings}, KBD-09, KBD-11): never from the code.
 */
public final class Commands {

    /**
     * A command: its id, its category, its title and one-line description (from the message catalog, KBD-03), what
     * it does and when it can. Its chord is the registry's, read from the bindings in effect.
     */
    public final class Command {
        private final String id;
        private final String category;
        private final String title;
        private final String description;
        private final Runnable action;
        private final BooleanSupplier enabled;

        Command(
                String id,
                String category,
                String title,
                String description,
                Runnable action,
                BooleanSupplier enabled) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.description = description;
            this.action = action;
            this.enabled = enabled;
        }

        public String id() {
            return id;
        }

        public String category() {
            return category;
        }

        public String title() {
            return title;
        }

        public String description() {
            return description;
        }

        public Runnable action() {
            return action;
        }

        /** The command's chord as the keymap in effect writes it ("Ctrl+K", "⌘K", "C-x C-s"); empty when none. */
        public String shortcutText() {
            return bindings.label(id);
        }

        public boolean isEnabled() {
            return enabled.getAsBoolean();
        }

        /** Why the command can't run now, as the palette says it beside the greyed row (PAL-02). */
        public String whyNot() {
            return enabled instanceof Gate gate
                    ? Catalog.text("unavailable." + gate.reason().get())
                    : Catalog.text("unavailable.notNow");
        }
    }

    /**
     * When a command can run, and why it can't otherwise: {@code reason} names an {@code unavailable.*} text, asked
     * for when it is shown, so a gate with two conditions says which one stops it.
     */
    public record Gate(BooleanSupplier test, Supplier<String> reason) implements BooleanSupplier {
        @Override
        public boolean getAsBoolean() {
            return test.getAsBoolean();
        }
    }

    /** A gate: the command runs while {@code test} holds, and otherwise says {@code unavailable.<reason>}. */
    public static Gate when(BooleanSupplier test, String reason) {
        return new Gate(test, () -> reason);
    }

    /** A gate whose reason depends on which condition stops it. */
    public static Gate when(BooleanSupplier test, Supplier<String> reason) {
        return new Gate(test, reason);
    }

    private final List<Command> commands = new ArrayList<>();
    private BooleanSupplier suspended = () -> false;
    private Predicate<KeyEvent> yield = e -> false;
    private Keybindings bindings = new Keybindings(Keymap.load(Keymap.DEFAULT), Map.of(), app.arana.Os.isMac());
    /** The keys of a sequence typed so far ({@code C-x} of {@code C-x C-s}); empty between commands. */
    private List<KeyStroke> pending = List.of();

    private Consumer<String> onPrefix = prefix -> {};

    /** Registers command {@code id}, its title and description read from the catalog's {@code command.<id>}. */
    public Command add(String id, String category, Runnable action) {
        return add(id, category, action, () -> true);
    }

    public Command add(String id, String category, Runnable action, BooleanSupplier enabled) {
        return register(new Command(
                id,
                Catalog.text("category."
                        + category.toLowerCase(java.util.Locale.ROOT).replace(" ", "")),
                Catalog.text("command." + id),
                Catalog.text("command." + id + ".desc"),
                action,
                enabled));
    }

    /** A command whose title is given here rather than in the catalog: for the tests' own commands. */
    public Command addTitled(String id, String title, Runnable action) {
        return register(new Command(id, "Test", title, "", action, () -> true));
    }

    private Command register(Command c) {
        commands.add(c);
        return c;
    }

    /** The bindings in effect: the keymap, then the user's own (KBD-11). Changing them takes effect at once. */
    public void setBindings(Keybindings bindings) {
        this.bindings = bindings;
        pending = List.of();
    }

    public Keybindings bindings() {
        return bindings;
    }

    /** Told the keys of a sequence typed so far ("C-x"), to show while the rest is awaited; "" when it ends. */
    public void setOnPrefix(Consumer<String> onPrefix) {
        this.onPrefix = onPrefix;
    }

    public List<Command> all() {
        return List.copyOf(commands);
    }

    public Optional<Command> byId(String id) {
        return commands.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public void run(String id) {
        byId(id).filter(Command::isEnabled).ifPresent(c -> c.action().run());
    }

    /** While {@code suspended} is true (the palette is open) shortcuts are left to the focused control. */
    public void setSuspended(BooleanSupplier suspended) {
        this.suspended = suspended;
    }

    /** Keys {@code yield} picks are left to the focused control even when a command has them (a find field's Esc). */
    public void setYield(Predicate<KeyEvent> yield) {
        this.yield = yield;
    }

    public void install(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::dispatch);
    }

    /**
     * Runs the command a key completes. A key that starts a longer chord ({@code C-x}) is held until the next one;
     * a chord that runs several commands runs the first that can, and when none can the key goes on to the focused
     * control.
     */
    void dispatch(KeyEvent e) {
        if (suspended.getAsBoolean() || yield.test(e)) {
            return;
        }
        KeyStroke stroke = KeyStroke.of(e);
        if (stroke == null) {
            return; // a modifier on its own
        }
        List<KeyStroke> sequence = new ArrayList<>(pending);
        sequence.add(stroke);
        boolean waiting = !pending.isEmpty();
        for (String id : bindings.commandsFor(sequence)) {
            Optional<Command> c = byId(id).filter(Command::isEnabled);
            if (c.isPresent()) {
                endSequence();
                e.consume();
                c.get().action().run();
                return;
            }
        }
        if (bindings.isPrefix(sequence)) {
            pending = List.copyOf(sequence);
            onPrefix.accept(prefixHint(pending));
            e.consume();
            return;
        }
        endSequence();
        if (waiting) {
            e.consume(); // the second key of a chord that isn't bound: it is not typed into the field either
        }
    }

    /** The most next keys the hint lists before it says there are more. */
    static final int HINT_KEYS = 8;

    /**
     * KBD-14: what the status bar says while a prefix waits, which-key style: the prefix, then each key that can
     * follow it with the command it runs ({@code C-x …  b Go to request · C-s Save}).
     */
    String prefixHint(List<KeyStroke> prefix) {
        var next = new ArrayList<String>();
        for (var entry : bindings.continuations(prefix).entrySet()) {
            String title = entry.getValue().stream()
                    .map(this::byId)
                    .flatMap(Optional::stream)
                    .map(Command::title)
                    .findFirst()
                    .orElse("…");
            next.add(entry.getKey() + " " + title);
        }
        String head = bindings.label(prefix) + " …";
        if (next.isEmpty()) {
            return head;
        }
        String shown = String.join(" · ", next.subList(0, Math.min(HINT_KEYS, next.size())));
        return head + "  " + shown + (next.size() > HINT_KEYS ? " · …" : "");
    }

    private void endSequence() {
        if (!pending.isEmpty()) {
            pending = List.of();
            onPrefix.accept("");
        }
    }
}
