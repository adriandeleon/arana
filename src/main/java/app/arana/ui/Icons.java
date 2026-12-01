package app.arana.ui;

import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/** Names icon-only controls: the tooltip and the accessible text from one string (TBAR-01). */
final class Icons {

    private static final Duration TOOLTIP_DELAY = Duration.millis(500);

    private Icons() {}

    /** Sets {@code control}'s accessible text and tooltip to {@code name}, so a screen reader says what is shown. */
    static void name(Control control, String name) {
        control.setAccessibleText(name);
        Tooltip tooltip = control.getTooltip();
        if (tooltip == null) {
            tooltip = new Tooltip();
            tooltip.setShowDelay(TOOLTIP_DELAY);
            control.setTooltip(tooltip);
        }
        tooltip.setText(name);
    }

    /** A command's name as a tooltip shows it: its title, then its chord from the binding (TBAR-03). */
    static String commandName(Commands commands, String id) {
        return commands.byId(id)
                .map(c -> c.shortcutText().isEmpty() ? c.title() : c.title() + " (" + c.shortcutText() + ")")
                .orElse(id);
    }
}
