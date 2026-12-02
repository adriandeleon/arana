package app.arana.instance;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.jspecify.annotations.Nullable;

/**
 * An advisory lock on the config folder (CLI-08): the Arana that holds it knows it is alone there, and a second one
 * started on the same folder with {@code --new-instance} knows it is not, and says so, since the two save the same
 * settings file. The lock is held for the process's life; the OS drops it when the process ends, crash or not.
 */
public final class ConfigLock implements AutoCloseable {

    /** The lock file, in the config folder. */
    public static final String FILE = "arana.lock";

    private final @Nullable FileChannel channel;
    private final @Nullable FileLock lock;
    private final boolean alone;

    private ConfigLock(@Nullable FileChannel channel, @Nullable FileLock lock, boolean alone) {
        this.channel = channel;
        this.lock = lock;
        this.alone = alone;
    }

    /**
     * Takes the lock on {@code dir}, or finds another process holding it. A folder that can't be written takes no
     * lock and reports nothing: it is no reason to keep Arana from starting.
     */
    public static ConfigLock take(Path dir) {
        FileChannel channel = null;
        try {
            Files.createDirectories(dir);
            channel = FileChannel.open(dir.resolve(FILE), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                return new ConfigLock(null, null, false);
            }
            return new ConfigLock(channel, lock, true);
        } catch (OverlappingFileLockException e) {
            // This process holds it already (a second window in the tests): another holder, as far as this one knows.
            closeQuietly(channel);
            return new ConfigLock(null, null, false);
        } catch (IOException | RuntimeException e) {
            closeQuietly(channel);
            return new ConfigLock(null, null, true);
        }
    }

    /** Whether this process is the only Arana on the folder: false when another one holds the lock. */
    public boolean alone() {
        return alone;
    }

    @Override
    public void close() {
        try {
            if (lock != null && lock.isValid()) {
                lock.release();
            }
        } catch (IOException e) {
            // released when the channel closes anyway
        }
        closeQuietly(channel);
    }

    private static void closeQuietly(@Nullable FileChannel channel) {
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException e) {
                // nothing left to release
            }
        }
    }
}
