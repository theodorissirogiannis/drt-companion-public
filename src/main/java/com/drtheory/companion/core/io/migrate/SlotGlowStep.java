package com.drtheory.companion.core.io.migrate;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 3.2.0: two settings changed section, both copied when the new key is absent (idempotent, the old keys stay):
 *
 * <ul>
 *   <li>{@code hud.slotOverlay} (the container slot glow) is now the QoL setting {@code qol.slotGlow}; {@code
 *       hud.slotOverlay} stays as the switch of the HUD's own icon outlines.
 *   <li>{@code channel.chatChannelTag} (the channel module's section) is now {@code hud.chatChannelTag}.
 * </ul>
 *
 * It runs after the settings-section steps, so a 3.1.x value ({@code ui.slotOverlay}, {@code ui.chatChannelTag}) has
 * already reached {@code hud.slotOverlay} / {@code channel.chatChannelTag}.
 */
public final class SlotGlowStep implements MigrationStep {

    @Override
    public String id() {
        return "drtcompanion:core/slot-glow";
    }

    @Override
    public String description() {
        return "the container slot glow became a QoL setting; the chat channel tag moved into the HUD section";
    }

    @Override
    public void apply(Context ctx) throws Exception {
        File f = ctx.configFile();
        if (!f.isFile()) return;
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            root = parsed.getAsJsonObject();
        } catch (RuntimeException unreadable) {
            return; // CompanionConfig quarantines a file it cannot read
        }
        if (!convert(root)) return;
        AtomicFiles.write(f, Gsons.PRETTY.toJson(root));
        ctx.log().info("slot-glow: slot glow and channel tag values copied to their new sections");
    }

    /** Converts {@code root} in place; false when there was nothing to copy. */
    static boolean convert(JsonObject root) {
        boolean a = copy(root, "hud", "slotOverlay", "qol", "slotGlow");
        boolean b = copy(root, "channel", "chatChannelTag", "hud", "chatChannelTag");
        return a || b;
    }

    private static boolean copy(JsonObject root, String from, String fromKey, String to, String toKey) {
        JsonElement src = root.get(from);
        if (src == null || !src.isJsonObject() || !src.getAsJsonObject().has(fromKey)) return false;
        JsonElement dst = root.get(to);
        if (dst != null && !dst.isJsonObject()) return false; // not ours to replace
        if (dst == null) {
            dst = new JsonObject();
            root.add(to, dst);
        }
        if (dst.getAsJsonObject().has(toKey)) return false;
        dst.getAsJsonObject().add(toKey, src.getAsJsonObject().get(fromKey));
        return true;
    }
}
