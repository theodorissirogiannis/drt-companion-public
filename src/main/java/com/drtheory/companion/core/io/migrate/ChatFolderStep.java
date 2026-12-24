package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.DataLayout;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/**
 * The chat history lives in its own top-level folder, {@code chat/}. The 3.2.0 test jars moved it to {@code hud/chat/}; this
 * step moves it back when {@code hud/chat/} exists. A day file that is in both places is merged without losing a line (the lines
 * of the {@code hud/chat/} copy are appended; an identical copy is dropped; a file that is not a {@code .jsonl} day file is kept
 * beside the other as {@code <name>.from-hud}). The {@code MOVED-TO-3.2.0.txt} note the data-layout step left in {@code chat/}
 * is removed. A second run finds no {@code hud/chat/} and does nothing.
 */
public final class ChatFolderStep implements MigrationStep {

    @Override
    public String id() {
        return "drtcompanion:core/chat-folder";
    }

    @Override
    public String description() {
        return "chat history back in its own folder";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File root = ctx.dataDir();
        Path from = new File(new File(root, DataLayout.HUD), DataLayout.CHAT).toPath();
        Path to = new File(root, DataLayout.CHAT).toPath();
        if (Files.isDirectory(from)) {
            Files.createDirectories(to);
            File[] kids = from.toFile().listFiles();
            if (kids == null) throw new IOException("cannot list " + from);
            int n = 0;
            for (File f : kids) {
                if (f.isFile()) {
                    place(ctx, f.toPath(), to.resolve(f.getName()));
                    n++;
                }
            }
            ctx.log().info("chat-folder: {} files moved from hud/chat to chat", n);
            String[] left = from.toFile().list();
            if (left != null && left.length == 0) Files.delete(from);
        }
        Files.deleteIfExists(to.resolve(DataLayout.MOVED_MARKER));
    }

    private static void place(Context ctx, Path src, Path dst) throws IOException {
        if (!Files.exists(dst)) {
            Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE);
            return;
        }
        if (Arrays.equals(Files.readAllBytes(src), Files.readAllBytes(dst))) {
            Files.delete(src);
        } else if (dst.getFileName().toString().endsWith(".jsonl")) {
            String add = Files.readString(src, StandardCharsets.UTF_8);
            if (!add.isEmpty() && !add.endsWith("\n")) add += "\n";
            if (Files.size(dst) > 0 && !endsWithNewline(dst))
                Files.writeString(dst, "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            Files.writeString(dst, add, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            Files.delete(src);
            ctx.log().info("chat-folder: merged {} into chat/", dst.getFileName());
        } else {
            Path other = dst.resolveSibling(dst.getFileName() + ".from-hud");
            Files.move(src, other, StandardCopyOption.ATOMIC_MOVE);
            ctx.log().info("chat-folder: kept both {} and {}", dst.getFileName(), other.getFileName());
        }
    }

    private static boolean endsWithNewline(Path p) throws IOException {
        byte[] b = Files.readAllBytes(p);
        return b[b.length - 1] == '\n';
    }
}
