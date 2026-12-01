package app.arana.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import javafx.scene.Scene;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import org.jspecify.annotations.Nullable;

/**
 * Every action Arana has, with its shortcut. The palette lists them; one scene-wide key filter runs them, so a
 * shortcut works wherever focus is (a text field included) and nothing needs the mouse.
 */
public final class Commands {

    public record Command(
            String id,
            String category,
            String title,
            @Nullable KeyCombination key,
            Runnable action,
            BooleanSupplier enabled) {

        public String shortcutText() {
            return key == null ? "" : key.getDisplayText();
        }

        public boolean isEnabled() {
            return enabled.getAsBoolean();
        }
    }

    private final List<Command> commands = new ArrayList<>();
    private BooleanSupplier suspended = () -> false;
    private Predicate<KeyEvent> yield = e -> false;

    public Command add(String id, String category, String title, @Nullable String key, Runnable action) {
        return add(id, category, title, key, action, () -> true);
    }

    public Command add(
            String id, String category, String title, @Nullable String key, Runnable action, BooleanSupplier enabled) {
        var c = new Command(id, category, title, key == null ? null : KeyCombination.valueOf(key), action, enabled);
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
