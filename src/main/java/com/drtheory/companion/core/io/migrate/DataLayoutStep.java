package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.DataLayout;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 3.2.0: every file of the data folder moves into the folder of the module that owns it ({@link DataLayout}). Each move is one
 * atomic rename inside the data folder (the full backup sits beside it, so moves never touch it). A file already at its new place
 * with nothing at the old one is skipped, so a run that stopped half way continues and a second run does nothing; a file at both
 * places is an error (the runner then restores the backup). The data folder and every old folder the move emptied get a short
 * {@value DataLayout#MOVED_MARKER}; a file the layout does not know stays where it is and is logged.
 */
public final class DataLayoutStep implements MigrationStep {

    @Override
    public String id() {
        return "drtcompanion:core/data-layout";
    }

    @Override
    public String description() {
        return "data files moved into one folder per module";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File root = ctx.dataDir();
        if (!root.isDirectory()) return;
        List<String> moved = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        File[] top = root.listFiles();
        if (top == null) throw new IOException("cannot list " + root);
        for (File f : top) {
            String name = f.getName();
            if (f.isFile()) {
                if (name.equals(DataLayout.MOVED_MARKER) || name.equals(DataLayout.UPGRADE_FILE)) continue;
                move(root, name, moved, unknown);
            } else if (name.equals(DataLayout.STATE)) {
                for (File g : listOf(f)) move(root, name + "/" + g.getName(), moved, unknown);
            } else if (name.equals(DataLayout.ARCHIVE)) {
                for (File w : listOf(f))
                    for (File g : listOf(w)) move(root, name + "/" + w.getName() + "/" + g.getName(), moved, unknown);
            } else if (DataLayout.folders().containsKey(name)) {
                move(root, name, moved, unknown);
            } else if (!List.of("debug", "map", DataLayout.CORE, DataLayout.CHAT)
                    .contains(name)) {
                unknown.add(name + "/");
            }
        }
        for (String u : unknown) ctx.log().info("data-layout: left in place (not a known file): {}", u);
        ctx.log().info("data-layout: {} items moved", moved.size());
        marker(root, moved, unknown);
        for (String old : List.of(DataLayout.STATE, DataLayout.ARCHIVE, "runs", "outside-runs")) {
            File d = new File(root, old);
            boolean emptied = moved.stream().anyMatch(m -> m.startsWith(old + "/") || m.startsWith(old + " "));
            if (emptied || d.isDirectory() && new File(d, DataLayout.MOVED_MARKER).isFile()) leaveMarker(d, moved);
        }
        removeEmptyArchive(root);
    }

    private static File[] listOf(File dir) {
        File[] kids = dir.listFiles();
        return kids == null ? new File[0] : kids;
    }

    private static void move(File root, String oldRel, List<String> moved, List<String> unknown) throws IOException {
        if (oldRel.endsWith("/" + DataLayout.MOVED_MARKER)) return;
        File old = root.toPath().resolve(oldRel).toFile();
        if (old.isDirectory() && onlyTheMarker(old)) return; // an old folder the first run emptied
        String newRel = DataLayout.target(oldRel);
        if (newRel == null) {
            unknown.add(oldRel);
            return;
        }
        Path from = root.toPath().resolve(oldRel);
        Path to = root.toPath().resolve(newRel);
        if (Files.exists(to)) {
            if (Files.isDirectory(to) && Files.isDirectory(from) && isEmptyDir(to)) Files.delete(to);
            else throw new IOException(oldRel + " and " + newRel + " both exist; nothing was overwritten");
        }
        Files.createDirectories(to.getParent());
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to);
        }
        moved.add(oldRel + " -> " + newRel);
    }

    private static boolean onlyTheMarker(File dir) {
        String[] kids = dir.list();
        return kids != null && kids.length == 1 && kids[0].equals(DataLayout.MOVED_MARKER);
    }

    private static boolean isEmptyDir(Path d) throws IOException {
        try (Stream<Path> s = Files.list(d)) {
            return s.findAny().isEmpty();
        }
    }

    private static void removeEmptyArchive(File root) throws IOException {
        File a = new File(root, DataLayout.ARCHIVE);
        File[] wipes = a.listFiles(File::isDirectory);
        if (wipes != null) for (File w : wipes) if (isEmptyDir(w.toPath())) Files.delete(w.toPath());
    }

    private static void marker(File root, List<String> moved, List<String> unknown) throws IOException {
        File m = new File(root, DataLayout.MOVED_MARKER);
        if (m.exists()) return;
        StringBuilder sb = new StringBuilder();
        sb.append("DRT Companion 3.2.0 moved the files of this folder into one folder per module.\n")
                .append("Base files are in core/, run logs in capture/, map data in map/, and so on.\n")
                .append("Nothing was deleted; a full backup was made before the move.\n\n");
        for (String s : moved) sb.append(s).append('\n');
        if (!unknown.isEmpty()) sb.append("\nLeft where they were:\n");
        for (String s : unknown) sb.append(s).append('\n');
        Files.writeString(m.toPath(), sb.toString(), StandardCharsets.UTF_8);
    }

    private static void leaveMarker(File oldFolder, List<String> moved) throws IOException {
        File m = new File(oldFolder, DataLayout.MOVED_MARKER);
        if (m.exists()) return;
        Files.createDirectories(oldFolder.toPath());
        Files.writeString(
                m.toPath(),
                "This folder moved in DRT Companion 3.2.0: its files are now in the folder of the module that owns them.\n"
                        + "See " + DataLayout.MOVED_MARKER + " in the data folder for where each one went.\n",
                StandardCharsets.UTF_8);
    }
}
