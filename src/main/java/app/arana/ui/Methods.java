package app.arana.ui;

import java.util.List;
import java.util.Locale;

import javafx.scene.control.Label;

/** Coloured method badges (styled in arana.css by {@code method-<name>}). */
public final class Methods {

    public static final List<String> COMMON = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");

    private Methods() {}

    public static Label badge(String method) {
        var label = new Label();
        label.getStyleClass().add("method-badge");
        apply(label, method);
        return label;
    }

    public static void apply(Label label, String method) {
        String m = method == null || method.isBlank() ? "GET" : method.toUpperCase(Locale.ROOT);
        label.getStyleClass().removeIf(c -> c.startsWith("method-") && !c.equals("method-badge"));
        label.setText(
                switch (m) {
                    case "DELETE" -> "DEL";
                    case "OPTIONS" -> "OPT";
                    default -> m.length() > 5 ? m.substring(0, 5) : m;
                });
        label.getStyleClass().add("method-" + (COMMON.contains(m) ? m.toLowerCase(Locale.ROOT) : "other"));
    }
}
