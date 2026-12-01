package app.arana.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SET-03: how the Settings search ranks a row. */
class SettingsSearchTest {

    @Test
    void aTitleHitOutranksAKeywordHitAndAWholeWordOutranksPartOfOne() {
        var title = new SettingsSearch.Entry("Line numbers", "Number the response body's lines.", "Appearance", "");
        var keyword = new SettingsSearch.Entry("Wrap long lines", "", "Appearance", "numbers gutter");
        assertTrue(SettingsSearch.score("numbers", title) > SettingsSearch.score("numbers", keyword));

        var whole = new SettingsSearch.Entry("Dark theme", "", "Appearance", "");
        var part = new SettingsSearch.Entry("Darkness", "", "Appearance", "");
        assertTrue(SettingsSearch.score("dark", whole) > SettingsSearch.score("dark", part));
        assertTrue(SettingsSearch.score("dar", part) > 0, "a word start still matches");
    }

    @Test
    void everyWordHasToMatchAndABlankQueryMatchesAll() {
        var row = new SettingsSearch.Entry("Script timeout", "Seconds each script may run", "Requests", "node");
        assertTrue(SettingsSearch.score("script seconds", row) > 0);
        assertEquals(0, SettingsSearch.score("script colour", row));
        assertEquals(1, SettingsSearch.score("  ", row));
    }

    @Test
    void aRowsWholeTitleWinsATie() {
        var exact = new SettingsSearch.Entry("Theme", "", "Appearance", "");
        var other = new SettingsSearch.Entry("Theme colours", "", "Appearance", "");
        assertTrue(SettingsSearch.score("theme", exact) > SettingsSearch.score("theme", other));
    }
}
