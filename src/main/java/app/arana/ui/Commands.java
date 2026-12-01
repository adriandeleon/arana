package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import javafx.scene.Scene;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import app.arana.i18n.Catalog;
import org.jspecify.annotations.Nullable;

/**
 * Every action Arana has, with its shortcut. The palette lists them; one scene-wide key filter runs them, so a
 * shortcut works wherever focus is (a text field included) and nothing needs the mouse.
 */
public final class Commands {

    /**
     * A command: its id, its category, its title and one-line description (from the message catalog, KBD-03), its
     * chord, what it does and when it can.
     */
    public record Command(
            String id,
            String category,
            String title,
            String description,
            @Nullable KeyCombination key,
            Runnable action,
            BooleanSupplier enabled) {

        public String shortcutText() {
            return key == null ? "" : key.getDisplayText();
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
    public record Gate(BooleanSupplier test, java.util.function.Supplier<String> reason) implements BooleanSupplier {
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
    public static Gate when(BooleanSupplier test, java.util.function.Supplier<String> reason) {
        return new Gate(test, reason);
    }

    private final List<Command> commands = new ArrayList<>();
    private BooleanSupplier suspended = () -> false;
    private Predicate<KeyEvent> yield = e -> false;

    /** Registers command {@code id}, its title and description read from the catalog's {@code command.<id>}. */
    public Command add(String id, String category, @Nullable String key, Runnable action) {
        return add(id, category, key, action, () -> true);
    }

    public Command add(String id, String category, @Nullable String key, Runnable action, BooleanSupplier enabled) {
        return register(new Command(
                id,
                category,
                Catalog.text("command." + id),
                Catalog.text("command." + id + ".desc"),
                key == null ? null : KeyCombination.valueOf(key),
                action,
                enabled));
    }

    /** A command whose title is given here rather than in the catalog: for the tests' own commands. */
    public Command addTitled(String id, String title, @Nullable String key, Runnable action) {
        return register(new Command(
                id, "Test", title, "", key == null ? null : KeyCombination.valueOf(key), action, () -> true));
    }

    private Command register(Command c) {
        commands.add(c);
        return c;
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
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (suspended.getAsBoolean() || yield.test(e)) {
                return;
            }
            for (Command c : commands) {
                // Several commands may share a key (Esc cancels a run, else goes back to Run All): the first
                // enabled one wins; when none is, the key goes on to the focused control.
                if (c.key() != null && c.key().match(e) && c.isEnabled()) {
                    c.action().run();
                    e.consume();
                    return;
                }
            }
        });
    }
}
