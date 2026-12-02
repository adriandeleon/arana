package app.arana.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** ICON-23: a file's icon key comes from its name alone, and what is unknown gets the generic page. */
class FileIconsTest {

    @Test
    void requestFilesHaveTheirKeyWhateverTheCase() {
        assertEquals(FileIcons.HTTP, FileIcons.keyFor("users.http"));
        assertEquals(FileIcons.HTTP, FileIcons.keyFor("Health.REST"));
    }

    @Test
    void unknownAndNullFallBackToGeneric() {
        assertEquals(FileIcons.GENERIC, FileIcons.keyFor("notes.txt"));
        assertEquals(FileIcons.GENERIC, FileIcons.keyFor("http"));
        assertEquals(FileIcons.GENERIC, FileIcons.keyFor(""));
        assertEquals(FileIcons.GENERIC, FileIcons.keyFor(null));
        assertNotEquals(FileIcons.glyph(FileIcons.HTTP), FileIcons.glyph(FileIcons.GENERIC));
    }
}
