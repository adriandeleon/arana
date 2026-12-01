package app.arana.doc;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Watches a workspace folder and the folders under it (the ones {@link Workspace} reads) on a thread of its own,
 * and reports each path that was created, changed or deleted. It replaces polling: nothing is read or listed on
 * the FX thread, and nothing runs when nothing changes. {@link #close} stops the thread and frees the watch.
 */
public final class FolderWatcher implements AutoCloseable {

    private final WatchService watch;
    private final Map<WatchKey, Path> dirs = new ConcurrentHashMap<>();
    private final Consumer<Path> onChange;
    private final Thread thread;

    /** Starts watching {@code root}; {@code onChange} is called on the watcher's thread. */
    public FolderWatcher(Path root, Consumer<Path> onChange) throws IOException {
        this.watch = FileSystems.getDefault().newWatchService();
        this.onChange = onChange;
        registerTree(root);
        this.thread = Thread.ofPlatform().daemon().name("arana-watch").start(this::loop);
    }

    private void registerTree(Path start) {
        try {
            Files.walkFileTree(start, Set.of(), Workspace.MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(start) && Workspace.skips(dir)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    try {
                        WatchKey key = dir.register(
                                watch,
                                StandardWatchEventKinds.ENTRY_CREATE,
                                StandardWatchEventKinds.ENTRY_MODIFY,
                                StandardWatchEventKinds.ENTRY_DELETE);
                        dirs.put(key, dir);
                    } catch (IOException | ClosedWatchServiceException ignored) {
                        // unreadable or closing: the rest is still watched
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
            // the root went away: nothing to watch
        }
    }

    private void loop() {
        while (true) {
            WatchKey key;
            try {
                key = watch.take();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                return;
            }
            Path dir = dirs.get(key);
            for (WatchEvent<?> event : key.pollEvents()) {
                if (dir == null || event.kind() == StandardWatchEventKinds.OVERFLOW) {
                    continue;
                }
                Path changed = dir.resolve((Path) event.context());
                if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
                        && Files.isDirectory(changed)
                        && !Workspace.skips(changed)) {
                    registerTree(changed); // a new folder: watch it, and report the files already in it
                    try (var files = Files.list(changed)) {
                        files.forEach(onChange);
                    } catch (IOException ignored) {
                        // gone again
                    }
                }
                onChange.accept(changed);
            }
            if (!key.reset()) {
                dirs.remove(key);
            }
        }
    }

    @Override
    public void close() {
        try {
            watch.close();
        } catch (IOException ignored) {
            // closing anyway
        }
        thread.interrupt();
    }
}
