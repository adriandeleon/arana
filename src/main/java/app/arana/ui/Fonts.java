package app.arana.ui;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.text.Font;
import javafx.stage.Window;

import org.jspecify.annotations.Nullable;

/**
 * Inter, the interface font on every OS (ICON-02), and the scene stylesheet that applies it (ICON-01). Adapted from
 * the Pauta app template's {@code Fonts} and {@code Themes.installUiFont}.
 *
 * <p>{@link #load} registers Inter's four faces before any stylesheet is read: CSS naming a font that is not
 * registered yet silently falls back to the system face. {@link #install} then puts {@code ui-font.css} on every
 * window's scene, dialogs, popups, context menus and tooltips included: each lives in a scene of its own that the
 * app stylesheet does not reach.
 */
public final class Fonts {

    public static final String UI = "Inter";

    private static final String[] FILES = {
        "inter/Inter-Regular.ttf", "inter/Inter-Bold.ttf", "inter/Inter-Italic.ttf", "inter/Inter-BoldItalic.ttf",
    };

    /** The UI font sheet: Inter on {@code .root}. */
    static final String SHEET = Appearance.precompiled(
            "/app/arana/ui-font.css",
            Objects.requireNonNull(Fonts.class.getResource("/app/arana/ui-font.css"))
                    .toExternalForm());

    private static final String HOOKED = Fonts.class.getName() + ".hooked";
    private static boolean installed;

    private Fonts() {}

    /** Registers Inter's faces; returns how many loaded. Before any stylesheet is applied. */
    public static int load() {
        int loaded = 0;
        for (String file : FILES) {
            try (InputStream in = Fonts.class.getResourceAsStream("/app/arana/fonts/" + file)) {
                if (in != null && Font.loadFont(in, 12) != null) {
                    loaded++;
                }
            } catch (IOException e) {
                // one unreadable face is not worth failing a launch over
            }
        }
        return loaded;
    }

    /**
     * Attaches the UI font sheet to every window's scene, now and whenever a window opens or changes its scene.
     * Once, on the FX thread; later calls do nothing.
     */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(Fonts::hook);
            }
        });
        Window.getWindows().forEach(Fonts::hook);
    }

    /** Puts the sheet on {@code scene} now, so it is measured in the font it is drawn in. */
    public static Scene style(Scene scene) {
        add(scene);
        return scene;
    }

    private static void hook(Window window) {
        if (window.getProperties().putIfAbsent(HOOKED, Boolean.TRUE) != null) {
            return;
        }
        add(window.getScene());
        window.sceneProperty().addListener((obs, old, scene) -> add(scene));
    }

    private static void add(@Nullable Scene scene) {
        if (scene != null && !scene.getStylesheets().contains(SHEET)) {
            scene.getStylesheets().add(SHEET);
        }
    }
}
