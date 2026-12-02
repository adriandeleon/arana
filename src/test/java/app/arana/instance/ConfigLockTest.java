package app.arana.instance;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CLI-08: the first Arana on a config folder holds its lock; another one there learns it isn't alone. */
class ConfigLockTest {

    @Test
    void theFirstHoldsTheLockAndTheSecondKnows() throws Exception {
        Path dir = Files.createTempDirectory("arana-lock");
        try (ConfigLock first = ConfigLock.take(dir)) {
            assertTrue(first.alone());
            assertTrue(Files.exists(dir.resolve(ConfigLock.FILE)));
            try (ConfigLock second = ConfigLock.take(dir)) {
                assertFalse(second.alone(), "a second holder on the same folder is told");
            }
        }
        try (ConfigLock again = ConfigLock.take(dir)) {
            assertTrue(again.alone(), "the lock is free once the first lets it go");
        }
    }

    @Test
    void aFolderThatCantHoldALockKeepsNobodyOut() throws Exception {
        Path file = Files.createTempFile("arana-lock", ".txt"); // a file where the folder should be
        try (ConfigLock lock = ConfigLock.take(file)) {
            assertTrue(lock.alone());
        }
    }
}
