package com.drtheory.companion.platform;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The system's open-file dialog, through SDL3 ({@code SDL_ShowOpenFileDialog}; the game's LWJGL has no tinyfd). The dialog is
 * asynchronous: the answer comes back on the client thread. One dialog at a time.
 */
public final class FilePicker {

    private static final Logger LOG = LoggerFactory.getLogger("drtcompanion");

    /** The dialog that is open: its callback and the native strings SDL reads until it answers. */
    private record Open(
            SDL_DialogFileCallback callback,
            SDL_DialogFileFilter.Buffer filters,
            ByteBuffer name,
            ByteBuffer pattern,
            ByteBuffer location) {
        void free() {
            callback.free();
            filters.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
            MemoryUtil.memFree(location);
        }
    }

    private static @Nullable Open open;

    private FilePicker() {}

    /** Whether a dialog is open. */
    public static boolean busy() {
        return open != null;
    }

    /**
     * Asks for one JSON file, starting in {@code folder}. {@code chosen} gets the file, or null when the player cancelled;
     * {@code failed} runs when no dialog could be shown. Both run on the client thread.
     */
    public static void openJson(Path folder, String filterName, Consumer<@Nullable Path> chosen, Runnable failed) {
        if (open != null) return;
        Minecraft mc = Minecraft.getInstance();
        ByteBuffer name = MemoryUtil.memUTF8(filterName);
        ByteBuffer pattern = MemoryUtil.memUTF8("json");
        ByteBuffer location = MemoryUtil.memUTF8(folder.toAbsolutePath() + java.io.File.separator);
        SDL_DialogFileFilter.Buffer filters = SDL_DialogFileFilter.calloc(1);
        filters.get(0).name(name).pattern(pattern);
        SDL_DialogFileCallback cb = SDL_DialogFileCallback.create((user, list, filter) -> {
            // SDL may answer on another thread: read the path here, act on the client thread
            String path = null;
            boolean error = list == 0L;
            if (!error) {
                long first = MemoryUtil.memGetAddress(list);
                if (first != 0L) path = MemoryUtil.memUTF8(first);
            }
            String picked = path;
            mc.execute(() -> {
                Open o = open;
                open = null;
                if (o != null) o.free();
                if (error) failed.run();
                else chosen.accept(picked == null ? null : Path.of(picked));
            });
        });
        open = new Open(cb, filters, name, pattern, location);
        try {
            SDLDialog.SDL_ShowOpenFileDialog(cb, 0L, mc.getWindow().handle(), filters, location, false);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("[DRTCompanion] no file dialog: {}", e.toString());
            Open o = open;
            open = null;
            o.free();
            failed.run();
        }
    }
}
