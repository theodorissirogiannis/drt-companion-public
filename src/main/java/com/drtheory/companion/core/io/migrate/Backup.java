package com.drtheory.companion.core.io.migrate;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.atomic.AtomicLong;

/** The full pre-3.2.0 copy: the config file and the whole data folder, plus the way back. */
final class Backup {

    static final String CONFIG_NAME = "config";
    static final String DATA_NAME = "data";

    private Backup() {}

    static long sizeOf(Path root) throws IOException {
        if (!Files.exists(root)) return 0;
        AtomicLong n = new AtomicLong();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                n.addAndGet(a.size());
                return FileVisitResult.CONTINUE;
            }
        });
        return n.get();
    }

    /** Copies the config file and the data folder into {@code target} (created). */
    static void create(File configFile, File dataDir, Path target) throws IOException {
        Files.createDirectories(target);
        if (configFile.isFile()) {
            Files.createDirectories(target.resolve(CONFIG_NAME));
            Files.copy(
                    configFile.toPath(),
                    target.resolve(CONFIG_NAME).resolve(configFile.getName()),
                    StandardCopyOption.COPY_ATTRIBUTES);
        }
        copyTree(dataDir.toPath(), target.resolve(DATA_NAME));
    }

    /** Puts the data folder and the config file back as they were in {@code backup}. */
    static void restore(File configFile, File dataDir, Path backup) throws IOException {
        deleteChildren(dataDir.toPath());
        copyTree(backup.resolve(DATA_NAME), dataDir.toPath());
        Path cfg = backup.resolve(CONFIG_NAME).resolve(configFile.getName());
        if (Files.isRegularFile(cfg)) Files.copy(cfg, configFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        else Files.deleteIfExists(configFile.toPath());
    }

    private static void copyTree(Path from, Path to) throws IOException {
        Files.createDirectories(to);
        Files.walkFileTree(from, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
                Files.createDirectories(to.resolve(from.relativize(d).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                Files.copy(f, to.resolve(from.relativize(f).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteChildren(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (var s = Files.list(dir)) {
            for (Path p : (Iterable<Path>) s::iterator) deleteTree(p);
        }
    }

    static void deleteTree(Path p) throws IOException {
        Files.walkFileTree(p, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                Files.delete(f);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
