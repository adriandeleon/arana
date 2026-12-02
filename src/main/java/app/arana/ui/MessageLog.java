package app.arana.ui;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * The session's echo messages, newest first and bounded (DIAG-01). In memory only, never written to disk: the Debug
 * Log is the persistent record. No JavaFX here; {@link MessageLogView} is the view.
 */
public final class MessageLog {

    /** How a message reads in the echo area and the log: errors in red, warnings in amber (WIN-16). */
    public enum Severity {
        INFO,
        WARNING,
        ERROR
    }

    public record Entry(LocalTime time, String text, Severity severity) {}

    /** The newest 200 messages of the session (MLOG-08). */
    static final int MAX_ENTRIES = 200;
    /** The same text again within this long is one entry, moved to the top. */
    static final long REPEAT_MILLIS = 2000;

    private final Deque<Entry> entries = new ArrayDeque<>();
    private final List<Consumer<Entry>> listeners = new ArrayList<>();
    private int unreadErrors;
    private int dropped;

    /** Records a message; a blank one is not recorded. */
    public void add(String text, Severity severity, LocalTime now) {
        if (text.isBlank()) {
            return;
        }
        Entry newest = entries.peekFirst();
        boolean repeat = newest != null
                && newest.text().equals(text)
                && Duration.between(newest.time(), now).toMillis() < REPEAT_MILLIS;
        if (repeat) {
            entries.removeFirst();
        }
        Entry entry = new Entry(now, text, severity);
        entries.addFirst(entry);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
            dropped++;
        }
        if (severity == Severity.ERROR && !repeat) {
            unreadErrors++;
        }
        for (Consumer<Entry> listener : List.copyOf(listeners)) {
            listener.accept(entry);
        }
    }

    /** Newest first. */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    /** Errors since the log was last opened; kept even when the entry itself falls off the end (MLOG-07). */
    public int unreadErrors() {
        return unreadErrors;
    }

    /** How many of the oldest entries were cut to keep the log within {@link #MAX_ENTRIES} (PERF-11). */
    public int dropped() {
        return dropped;
    }

    public void markRead() {
        unreadErrors = 0;
    }

    public void clear() {
        entries.clear();
        unreadErrors = 0;
        dropped = 0;
    }

    public void addListener(Consumer<Entry> listener) {
        listeners.add(listener);
    }

    /**
     * A message's severity from its catalog key (MLOG-05), after Editora's {@code StatusSeverity.ofKey}: a
     * {@code status.*} key whose last segment holds {@code fail} or {@code error} is an error, one holding
     * {@code cannot} or {@code invalid} a warning, and any other key information. Pure.
     */
    public static Severity severityOf(String key) {
        if (!key.startsWith("status.")) {
            return Severity.INFO;
        }
        String last = key.substring(key.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        if (last.contains("fail") || last.contains("error")) {
            return Severity.ERROR;
        }
        if (last.contains("cannot") || last.contains("invalid")) {
            return Severity.WARNING;
        }
        return Severity.INFO;
    }
}
