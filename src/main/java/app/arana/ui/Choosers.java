package app.arana.ui;

import java.io.File;
import java.util.function.Function;

import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import org.jspecify.annotations.Nullable;

/**
 * Every file and folder chooser Arana opens goes through here. The OS's own dialog can't open in a headless test, so
 * a test answers in its place: {@link #answer} gets the chooser's title and returns the file, or null for Cancel.
 */
final class Choosers {

    /** The test's answer in place of the OS dialog, by the chooser's title; null shows the real dialog. */
    static volatile @Nullable Function<String, @Nullable File> answer;

    private Choosers() {}

    static @Nullable File open(FileChooser chooser, @Nullable Window owner) {
        var a = answer;
        return a != null ? a.apply(String.valueOf(chooser.getTitle())) : chooser.showOpenDialog(owner);
    }

    static @Nullable File save(FileChooser chooser, @Nullable Window owner) {
        var a = answer;
        return a != null ? a.apply(String.valueOf(chooser.getTitle())) : chooser.showSaveDialog(owner);
    }

    static @Nullable File folder(DirectoryChooser chooser, @Nullable Window owner) {
        var a = answer;
        return a != null ? a.apply(String.valueOf(chooser.getTitle())) : chooser.showDialog(owner);
    }
}
