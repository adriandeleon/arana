package app.arana.ui;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The palette reads its lists once per opening (PERF-08) and every row draws its own badge. */
@Tag("fx")
class CommandPaletteFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.boot();
    }

    @Test
    void typingFiltersWhatWasReadOnceAndEveryRowKeepsItsBadge() throws Exception {
        var reads = new AtomicInteger();
        List<CommandPalette.Item> requests = List.of(
                new CommandPalette.Item("Request", "List users", "", "", "GET", () -> {}),
                new CommandPalette.Item("Request", "Create user", "", "", "POST", () -> {}),
                new CommandPalette.Item("Request", "Delete user", "", "", "DELETE", () -> {}));
        CommandPalette palette = FxTestSupport.call(() -> {
            var p = new CommandPalette(
                    List::of,
                    () -> {
                        reads.incrementAndGet();
                        return requests;
                    },
                    List::of);
            var stage = new Stage();
            stage.setScene(new Scene(new javafx.scene.layout.StackPane(p), 800, 600));
            stage.show();
            p.show(CommandPalette.Mode.REQUESTS);
            return p;
        });
        for (String typed : List.of("#u", "#us", "#", "#user")) {
            FxTestSupport.run(() -> palette.lookupAll(".text-field").forEach(n -> {
                if (n instanceof javafx.scene.control.TextField f) {
                    f.setText(typed);
                }
            }));
            FxTestSupport.run(() -> {}); // the filter runs on the next pass
        }
        assertEquals(1, reads.get(), "read once per opening, filtered as typed");
        List<Boolean> badges = List.of();
        long until = System.nanoTime() + 10_000_000_000L;
        while (badges.size() < 3 && System.nanoTime() < until) {
            badges = FxTestSupport.call(() -> {
                palette.applyCss();
                palette.layout();
                return palette.lookupAll(".list-cell").stream()
                        .map(n -> (ListCell<?>) n)
                        .filter(c -> !c.isEmpty())
                        .map(c -> c.getGraphic() instanceof Parent row && row.lookup(".method-badge") != null)
                        .toList();
            });
            Thread.sleep(20); // the list lays its rows out on a pulse
        }
        assertEquals(3, badges.size());
        assertTrue(badges.stream().allMatch(b -> b), "every row has its badge: " + badges);
        FxTestSupport.run(() -> palette.getScene().getWindow().hide());
    }
}
