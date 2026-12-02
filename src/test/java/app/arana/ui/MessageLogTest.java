package app.arana.ui;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DIAG-01: newest first, bounded, cleared; MLOG-07: an unread error outlives its entry. */
class MessageLogTest {

    private static final LocalTime NOON = LocalTime.NOON;

    @Test
    void listsNewestFirstWithTheirTimes() {
        var log = new MessageLog();
        log.add("first", MessageLog.Severity.INFO, NOON);
        log.add("second", MessageLog.Severity.WARNING, NOON.plusSeconds(5));
        assertEquals(
                List.of("second", "first"),
                log.entries().stream().map(MessageLog.Entry::text).toList());
        assertEquals("12:00:05  second\n12:00:00  first", MessageLogView.asText(log.entries()));
    }

    @Test
    void dropsTheOldestPastTheCapAndCountsWhatWasCut() {
        var log = new MessageLog();
        log.add("an error", MessageLog.Severity.ERROR, NOON);
        for (int i = 0; i < MessageLog.MAX_ENTRIES; i++) {
            log.add("message " + i, MessageLog.Severity.INFO, NOON.plusSeconds(10 + i));
        }
        assertEquals(MessageLog.MAX_ENTRIES, log.entries().size());
        assertEquals(
                "message " + (MessageLog.MAX_ENTRIES - 1),
                log.entries().getFirst().text());
        assertEquals(1, log.dropped());
        assertEquals(1, log.unreadErrors(), "the evicted error still counts as unread");
    }

    @Test
    void clearEmptiesItAndAReadMarksErrorsRead() {
        var log = new MessageLog();
        log.add("broke", MessageLog.Severity.ERROR, NOON);
        log.markRead();
        assertEquals(0, log.unreadErrors());
        log.add("broke again", MessageLog.Severity.ERROR, NOON.plusSeconds(10));
        log.clear();
        assertTrue(log.entries().isEmpty());
        assertEquals(0, log.unreadErrors());
    }

    @Test
    void aBlankMessageIsNotKeptAndAQuickRepeatIsOneEntry() {
        var log = new MessageLog();
        log.add("", MessageLog.Severity.INFO, NOON);
        log.add("Saved a.http", MessageLog.Severity.INFO, NOON);
        log.add("Saved a.http", MessageLog.Severity.INFO, NOON.plusSeconds(1));
        assertEquals(1, log.entries().size());
        assertEquals(NOON.plusSeconds(1), log.entries().getFirst().time());
    }

    /** MLOG-05: a message's severity comes from its key's last word. */
    @org.junit.jupiter.api.Test
    void aKeyNamesItsSeverity() {
        org.junit.jupiter.api.Assertions.assertEquals(
                MessageLog.Severity.ERROR, MessageLog.severityOf("status.saveFailed"));
        org.junit.jupiter.api.Assertions.assertEquals(
                MessageLog.Severity.ERROR, MessageLog.severityOf("status.unexpectedError"));
        org.junit.jupiter.api.Assertions.assertEquals(
                MessageLog.Severity.WARNING, MessageLog.severityOf("status.cannotWatch"));
        org.junit.jupiter.api.Assertions.assertEquals(
                MessageLog.Severity.WARNING, MessageLog.severityOf("status.invalidSize"));
        org.junit.jupiter.api.Assertions.assertEquals(MessageLog.Severity.INFO, MessageLog.severityOf("status.saved"));
        org.junit.jupiter.api.Assertions.assertEquals(
                MessageLog.Severity.INFO, MessageLog.severityOf("curl.readFailed"), "only status keys are read");
    }
}
