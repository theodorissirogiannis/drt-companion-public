package com.drtheory.companion.feature.debug;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.input.BossBarState;
import com.drtheory.companion.platform.input.ContainerSnapshot;
import com.drtheory.companion.platform.input.Sidebar;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.network.chat.Component;

/**
 * The rows of the debug session, built from the input records ({@code platform.input}) the logger is handed: what the
 * server sent, in its own words, plus the change detection and throttles that keep long sessions small. It has no
 * Minecraft state of its own: {@link DebugLogger} owns the session and the polling and gives it a sink per file, so a
 * test feeds it records and reads the rows.
 *
 * <p>Files written: {@code hud.jsonl} (sidebar, tablist, bossbars), {@code containers.jsonl}, {@code actionbar.jsonl},
 * {@code particles.jsonl} (particles, sounds, vault and chest probes, fish variants), {@code channels.jsonl},
 * {@code perf.jsonl}, {@code dialogs.jsonl}.
 */
public final class DebugRows {

    public static final String HUD = "hud.jsonl";
    public static final String CONTAINERS = "containers.jsonl";
    public static final String ACTIONBAR = "actionbar.jsonl";
    public static final String PARTICLES = "particles.jsonl";
    public static final String CHANNELS = "channels.jsonl";
    public static final String PERF = "perf.jsonl";
    public static final String DIALOGS = "dialogs.jsonl";

    private static final long PARTICLE_WINDOW_MS = 2000L;
    private static final long SOUND_WINDOW_MS = 500L;
    private static final long CHANNEL_WINDOW_MS = 10000L;
    private static final int SEEN_LIMIT = 4096;
    private static final int CHANNEL_LIMIT = 512;

    /** Per channel id: when its last row was written, and how many payloads arrived since (the next row's count). */
    private static final class Chan {
        long lastRow;
        int pending;
    }

    private final BiConsumer<String, String> out;
    private final LongSupplier clock;

    /** particle type @ block -> last logged ms (one row per type/block per 2 s; particles arrive by the hundred). */
    private final Function<Component, String> describeBar;

    private final Map<String, Long> particleSeen = new HashMap<>();

    private final Map<String, Long> soundSeen = new HashMap<>();
    private final Map<String, Long> vaultParticleSeen = new HashMap<>();
    private final Map<String, Integer> vaultParticleIds = new HashMap<>();
    private final Map<String, Chan> channels = new HashMap<>();
    private String sidebarSig = "", tabSig = "", bossSig = "", lastAction = "";
    /** container title to the signature of its last full dump; a screen opened again with the same contents writes a short {@code container_same} row. */
    private final Map<String, String> containerSigs = new HashMap<>();

    private boolean containerReopened;

    /**
     * @param out receives {@code (file name, one JSON row)}
     * @param clock wall-clock milliseconds, for the throttles
     * @param describeBar the readable decoding of one boss bar's text (DR's glyph HUD as DRT reads it)
     */
    public DebugRows(BiConsumer<String, String> out, LongSupplier clock, Function<Component, String> describeBar) {
        this.out = out;
        this.clock = clock;
        this.describeBar = describeBar;
    }

    /** A fresh session folder starts from a clean slate: everything around you is "seen" again. */
    public void reset() {
        channels.clear();
        particleSeen.clear();
        sidebarSig = tabSig = bossSig = lastAction = "";
        containerSigs.clear();
        containerReopened = false;
    }

    /**
     * A container screen was opened: its first snapshot is written even when the contents equal the last one of that title, as a short
     * {@code container_same} row (the full dump is not repeated).
     */
    public void containerOpened() {
        containerReopened = true;
    }

    // ------------------------------------------------------------------ polled sources

    /** hud.jsonl: the sidebar, whenever its title or lines change. */
    public void sidebar(Sidebar s) {
        List<String> lines = new ArrayList<>();
        for (Sidebar.Entry e : s.entries()) lines.add(e.text() + "  =" + e.score());
        String sig = s.title() + lines;
        if (sig.equals(sidebarSig)) return;
        sidebarSig = sig;
        out.accept(
                HUD,
                Session.baseRow("sidebar")
                        .put("title", s.title())
                        .putStrings("lines", lines)
                        .toString());
    }

    /** hud.jsonl: the tab list's header and footer, whenever either changes. */
    public void tabList(TabHeader t) {
        String sig = t.header() + "\n" + t.footer();
        if (sig.equals(tabSig)) return;
        tabSig = sig;
        out.accept(
                HUD,
                Session.baseRow("tablist")
                        .put("header", t.header())
                        .put("footer", t.footer())
                        .toString());
    }

    /** hud.jsonl: the boss bars, whenever a text or a 5 % step of a bar changes. */
    public void bossBars(BossBarState b) {
        List<String> bosses = new ArrayList<>(), decoded = new ArrayList<>();
        StringBuilder bsig = new StringBuilder();
        for (BossBarState.Bar bar : b.bars()) {
            String n = Legacy.of(bar.name());
            bosses.add(n + "  " + Math.round(bar.progress() * 100) + "%");
            // DR's glyph HUD (2026-11) as DRT reads it: text runs, bar health / track, energy / mana ring.
            decoded.add(describeBar.apply(bar.name()));
            bsig.append(n).append('|').append(Math.round(bar.progress() * 20)).append(';'); // 5 % steps
        }
        if (bsig.toString().equals(bossSig)) return;
        bossSig = bsig.toString();
        out.accept(
                HUD,
                Session.withPos(Session.baseRow("bossbars"))
                        .putStrings("bars", bosses)
                        .putStrings("decoded", decoded)
                        .toString());
    }

    /** containers.jsonl: an open container with all its slots, re-dumped when its contents change. */
    public void container(ContainerSnapshot c) {
        StringBuilder sigB = new StringBuilder();
        List<String> rows = new ArrayList<>();
        for (ContainerSnapshot.SlotItem si : c.items()) {
            ItemRecord r = si.item();
            sigB.append(si.index())
                    .append('=')
                    .append(r.nbtHash)
                    .append('x')
                    .append(r.count)
                    .append(';');
            rows.add(Json.obj()
                    .put("slot", si.index())
                    .raw("item", r.toJson().toString())
                    .toString());
        }
        String sig = sigB.toString();
        boolean reopened = containerReopened;
        containerReopened = false;
        if (sig.equals(containerSigs.get(c.title()))) {
            if (reopened) // opened again, nothing changed since its last dump: note the opening, not the contents
            out.accept(
                        CONTAINERS,
                        Session.baseRow("container_same")
                                .put("title", c.title())
                                .put("screen", c.screen())
                                .put("slots", c.slotCount())
                                .put("items", c.items().size())
                                .toString());
            return;
        }
        containerSigs.put(c.title(), sig);
        StringBuilder arr = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) arr.append(i > 0 ? "," : "").append(rows.get(i));
        out.accept(
                CONTAINERS,
                Session.baseRow("container")
                        .put("title", c.title())
                        .put("screen", c.screen())
                        .put("slots", c.slotCount())
                        .raw("items", arr.append(']').toString())
                        .toString());
    }

    // ------------------------------------------------------------------ pushed sources

    /** True when {@code clean} is the action-bar line written last: it would be skipped. */
    public boolean repeatsAction(String clean) {
        return clean.equals(lastAction);
    }

    /** actionbar.jsonl: an action-bar line, consecutive duplicates skipped. */
    public void actionBar(String clean, String raw) {
        if (clean.equals(lastAction)) return;
        writeAction(clean, raw);
    }

    /**
     * Writes an action-bar line without the duplicate check and remembers it. The logger calls this after it opened the
     * session (which resets the last line): the line that opened the session is always written, even an empty one.
     */
    public void writeAction(String clean, String raw) {
        lastAction = clean;
        out.accept(
                ACTIONBAR,
                Session.baseRow("actionbar").put("text", clean).put("raw", raw).toString());
    }

    /** particles.jsonl: a particle, deduplicated per type, tint and block every 2 s. */
    public void particle(String type, double x, double y, double z, int count, String color) {
        long now = clock.getAsLong();
        String key = type + (color == null ? "" : color) + "@" + (int) Math.floor(x) + "," + (int) Math.floor(y) + ","
                + (int) Math.floor(z);
        if (throttled(particleSeen, key, now, PARTICLE_WINDOW_MS)) return;
        Json row = Session.baseRow("particle")
                .put("type", type)
                .put("x", round(x))
                .put("y", round(y))
                .put("z", round(z))
                .put("count", count);
        if (color != null) row.put("color", color);
        out.accept(PARTICLES, row.toString());
    }

    /** particles.jsonl: a sound, the same sound on the same block within 500 ms written once. */
    public void sound(String id, double x, double y, double z, float volume, float pitch, int entity) {
        long now = clock.getAsLong();
        String key = id + "@" + (int) Math.floor(x) + "," + (int) Math.floor(y) + "," + (int) Math.floor(z);
        if (throttled(soundSeen, key, now, SOUND_WINDOW_MS)) return;
        Json row = Session.baseRow("sound")
                .put("sound", id)
                .put("x", round(x))
                .put("y", round(y))
                .put("z", round(z))
                .put("volume", round(volume))
                .put("pitch", round(pitch));
        if (entity >= 0) row.put("entity", entity);
        out.accept(PARTICLES, row.toString());
    }

    /**
     * particles.jsonl: a particle over a vault block, one {@code vault_particle} row per particle id and vault every
     * 2 s; {@code mapped} is the type that id maps to (null = not a known type id), {@code currentType} what the vault
     * has now, and {@code idSeen} counts the packets of that id seen over vaults so far.
     */
    public void vaultParticle(String id, int vx, int vy, int vz, String mapped, String currentType) {
        int n = vaultParticleIds.merge(id, 1, Integer::sum);
        long now = clock.getAsLong();
        String key = id + "@" + vx + "," + vy + "," + vz;
        if (throttled(vaultParticleSeen, key, now, PARTICLE_WINDOW_MS)) return;
        Json row = Session.baseRow("vault_particle")
                .put("particle", id)
                .put("known", mapped != null)
                .put("vx", vx)
                .put("vy", vy)
                .put("vz", vz)
                .put("currentType", currentType == null ? "unknown" : currentType)
                .put("idSeen", n);
        if (mapped != null) row.put("mappedType", mapped);
        out.accept(PARTICLES, row.toString());
    }

    /** particles.jsonl: the first typed chest particle at a spot, with the block column under it. */
    public void chestProbe(String particle, double x, double y, double z, String type, String block, String column) {
        out.accept(
                PARTICLES,
                Session.baseRow("chest_probe")
                        .put("particle", particle)
                        .put("type", type)
                        .put("x", round(x))
                        .put("y", round(y))
                        .put("z", round(z))
                        .put("block", block)
                        .put("column", column)
                        .toString());
    }

    /** particles.jsonl: any block or state change at a known chest position. */
    public void chestState(
            int x, int y, int z, String oldBlock, String newBlock, String oldState, String newState, boolean ominous) {
        Json row = Session.baseRow("chest_state")
                .put("x", x)
                .put("y", y)
                .put("z", z)
                .put("oldBlock", oldBlock)
                .put("newBlock", newBlock)
                .put("ominous", ominous);
        if (oldState != null) row.put("oldState", oldState);
        if (newState != null) row.put("newState", newState);
        out.accept(PARTICLES, row.toString());
    }

    /** particles.jsonl: a tropical fish variant missing from {@code FishVariants}. */
    public void unknownFishVariant(String variant, double x, double y, double z) {
        out.accept(
                PARTICLES,
                Session.baseRow("fish_variant_unknown")
                        .put("variant", variant)
                        .put("x", round(x))
                        .put("y", round(y))
                        .put("z", round(z))
                        .toString());
    }

    /** perf.jsonl: the object of {@code MapPerf.report}. */
    public void perf(String json) {
        out.accept(PERF, Session.baseRow("perf").raw("perf", json).toString());
    }

    /** dialogs.jsonl: a row built by {@link DialogCapture}. */
    public void dialog(Json row) {
        out.accept(DIALOGS, row.toString());
    }

    /** hud.jsonl: a row from elsewhere (CrossbowHud's off-hand state, hot-zone events, map clicks). */
    public void hud(Json row) {
        out.accept(HUD, row.toString());
    }

    /**
     * channels.jsonl: a custom payload arrived. One row per channel id per 10 s, {@code count} = payloads since the
     * previous row; the first payload of an id is written at once ({@code first}).
     */
    public void channel(String id) {
        long now = clock.getAsLong();
        Chan c = channels.get(id);
        if (c == null) {
            if (channels.size() > CHANNEL_LIMIT) return;
            c = new Chan();
            channels.put(id, c);
            c.lastRow = now;
            out.accept(
                    CHANNELS,
                    Session.baseRow("channel")
                            .put("id", id)
                            .put("count", 1)
                            .put("first", true)
                            .toString());
            return;
        }
        c.pending++;
        if (now - c.lastRow >= CHANNEL_WINDOW_MS) writeChannel(id, c, now);
    }

    /** Writes the counts of channels that went quiet (their window ended with payloads still uncounted). */
    public void flushChannels() {
        long now = clock.getAsLong();
        for (Map.Entry<String, Chan> e : channels.entrySet())
            if (e.getValue().pending > 0 && now - e.getValue().lastRow >= CHANNEL_WINDOW_MS)
                writeChannel(e.getKey(), e.getValue(), now);
    }

    private void writeChannel(String id, Chan c, long now) {
        out.accept(
                CHANNELS,
                Session.baseRow("channel").put("id", id).put("count", c.pending).toString());
        c.pending = 0;
        c.lastRow = now;
    }

    /** True when {@code key} was seen less than {@code windowMs} ago; otherwise records it as seen now. */
    private static boolean throttled(Map<String, Long> seen, String key, long now, long windowMs) {
        Long last = seen.get(key);
        if (last != null && now - last < windowMs) return true;
        if (seen.size() > SEEN_LIMIT) seen.clear();
        seen.put(key, now);
        return false;
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
