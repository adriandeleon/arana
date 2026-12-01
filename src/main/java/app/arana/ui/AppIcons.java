package app.arana.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 * Arana's icon on every window it opens: the title bar, the task bar and the window switcher (REPO-10). The sizes are
 * the PNGs {@code scripts/make-icons.sh} renders from {@code branding/arana.svg}; the platform picks the one it needs.
 */
final class AppIcons {

    static final int[] SIZES = {16, 32, 64, 128, 256};

    private static @org.jspecify.annotations.Nullable List<Image> images;

    private AppIcons() {}

    /** The icon at every size, read once. */
    static synchronized List<Image> images() {
        List<Image> read = images;
        if (read == null) {
            List<Image> loaded = new ArrayList<>();
            for (int size : SIZES) {
                var url = AppIcons.class.getResource("/app/arana/icons/app-" + size + ".png");
                if (url != null) {
                    loaded.add(new Image(url.toExternalForm()));
                }
            }
            read = List.copyOf(loaded);
            images = read;
        }
        return read;
    }

    /** Gives {@code stage} the icon, unless it has one already. */
    static void apply(Stage stage) {
        if (stage.getIcons().isEmpty()) {
            stage.getIcons().addAll(images());
        }
    }
}
