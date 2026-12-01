package app.arana.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class AppStateTest {

    @Test
    void environmentChoicesKeepTheNewest() {
        var state = new AppState();
        for (int i = 0; i < AppState.MAX_ENVIRONMENT_CHOICES + 10; i++) {
            state.chooseEnvironment("/f" + i + ".http", "dev");
        }
        assertEquals(AppState.MAX_ENVIRONMENT_CHOICES, state.environments.size());
        assertFalse(state.environments.containsKey("/f0.http"));
        assertTrue(state.environments.containsKey("/f" + (AppState.MAX_ENVIRONMENT_CHOICES + 9) + ".http"));
        state.chooseEnvironment("/f20.http", "prod"); // chosen again: now the newest
        state.chooseEnvironment("/new.http", "dev");
        assertTrue(state.environments.containsKey("/f20.http"));
    }

    @Test
    void trustedFoldersKeepTheNewest() {
        var state = new AppState();
        for (int i = 0; i < AppState.MAX_TRUSTED_FOLDERS + 3; i++) {
            state.trust(Path.of("/work/p" + i));
        }
        assertEquals(AppState.MAX_TRUSTED_FOLDERS, state.trustedFolders.size());
        assertFalse(state.isTrusted(Path.of("/work/p0")));
        assertTrue(state.isTrusted(Path.of("/work/p" + (AppState.MAX_TRUSTED_FOLDERS + 2) + "/sub")));
    }
}
