package app.arana.ui;

import java.util.Locale;

import org.jspecify.annotations.Nullable;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2AL;

/**
 * A file's icon in the sidebar (ICON-23): {@link #keyFor} is a pure function from the file's name to an icon key, and
 * a name it does not know gets {@link #GENERIC}, the plain document, so a new type never changes the look.
 */
final class FileIcons {

    /** A request file: {@code .http} or {@code .rest}. */
    static final String HTTP = "http";

    /** Any other file. */
    static final String GENERIC = "generic";

    private FileIcons() {}

    /** The icon key for a file named {@code name}, by its extension, ignoring case; {@link #GENERIC} when unknown. */
    static String keyFor(@Nullable String name) {
        if (name == null) {
            return GENERIC;
        }
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".http") || n.endsWith(".rest") ? HTTP : GENERIC;
    }

    /** The glyph for {@code key}: a request file keeps the page with lines, anything else the plain page. */
    static Ikon glyph(String key) {
        return HTTP.equals(key) ? Material2AL.DESCRIPTION : Material2AL.INSERT_DRIVE_FILE;
    }

    /** The icon node for a file named {@code name}, styled {@code file-icon}. */
    static FontIcon forFileName(@Nullable String name) {
        var icon = new FontIcon(glyph(keyFor(name)));
        icon.getStyleClass().add("file-icon");
        return icon;
    }
}
