package com.drtheory.companion.feature.capture.finds;

import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.event.ProfessionEvent;
import com.drtheory.companion.core.domain.event.SessionEvent;
import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.domain.stats.Find;
import com.drtheory.companion.core.domain.stats.FindLore;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.session.SessionLocation;
import java.io.File;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/**
 * The game side of the find tracking: the one {@link FindTracker} and {@link ProfileLog} of the process, wired to the player, the
 * data folder and the session, and fed by the Profile reader, the armor slots, the system lines and the profession and session
 * events. Capture offers them as the {@code PlayerFinds} and {@code PlayerProfile} services.
 */
public final class FindLive {

    /** How long the player bar's area counts as read, ms. */
    private static final long AREA_FRESH_MS = 5000;

    private static final Map<String, ItemRecord> ARMOR = new HashMap<>();

    private static final FindTracker FINDS = new FindTracker(new GameFinds());
    private static final ProfileLog PROFILE = new ProfileLog(new GameProfile());

    private FindLive() {}

    public static FindTracker finds() {
        return FINDS;
    }

    public static ProfileLog profile() {
        return PROFILE;
    }

    /** A Profile page was read. */
    public static void onProfile(ProfileReading r) {
        PROFILE.onReading(r);
        FINDS.onProfile(r);
    }

    /** The item in an armor slot ({@code armor:head} and so on) as the inventory watcher read it, null when the slot is empty. */
    public static void armor(String slot, @Nullable ItemRecord r) {
        if (ARMOR.get(slot) == r) return;
        if (r == null) ARMOR.remove(slot);
        else ARMOR.put(slot, r);
        Map<Find, Double> lore = new EnumMap<>(Find.class);
        if (r != null)
            for (String line : r.lore) {
                FindLore l = FindLore.of(Strip.strip(line).trim());
                if (l != null) lore.merge(l.find(), l.value(), Double::sum);
            }
        FINDS.onArmor(slot.substring(slot.indexOf(':') + 1), r == null ? null : r.cleanName(), lore);
    }

    /** A system line (colour codes removed). */
    public static void onChat(String clean) {
        FINDS.onChat(clean);
    }

    public static void onFishBuff(ProfessionEvent.FishBuff e) {
        FINDS.onFishBuff(e.buff(), e.seconds());
    }

    public static void onHotZone(SessionEvent.HotZone e) {
        FINDS.onHotZone(e.zone(), e.remaining());
    }

    /** The connection ended. */
    public static void reset() {
        FINDS.reset();
        ARMOR.clear();
    }

    private static @Nullable String character() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc == null ? null : mc.player;
        return p == null ? null : PlayerState.characterKey(p.getUUID());
    }

    private static @Nullable File dir() {
        return DataDirs.of(DataLayout.CAPTURE);
    }

    private static final class GameFinds implements FindTracker.Env {
        @Override
        public long now() {
            return System.currentTimeMillis();
        }

        @Override
        public @Nullable String character() {
            return FindLive.character();
        }

        @Override
        public @Nullable String guild() {
            return PlayerState.guild();
        }

        @Override
        public @Nullable String area() {
            SessionLocation.PlayerBar bar = SessionLocation.playerBar();
            return bar != null && now() - SessionLocation.parsedAt() <= AREA_FRESH_MS ? bar.area() : null;
        }

        @Override
        public FindTracker.@Nullable Hot hotZone(long now) {
            String zone = HotZone.region(now);
            return zone == null ? null : new FindTracker.Hot(zone, now + HotZone.secondsLeft(now) * 1000);
        }

        @Override
        public @Nullable File dir() {
            return FindLive.dir();
        }

        @Override
        public void drift(Json row) {
            Channels.EVENTS.write(new ChannelRow.Hud(row));
        }
    }

    private static final class GameProfile implements ProfileLog.Env {
        @Override
        public @Nullable String character() {
            return FindLive.character();
        }

        @Override
        public boolean saving() {
            return Session.saving();
        }

        @Override
        public @Nullable File file() {
            File dir = FindLive.dir();
            return dir == null ? null : new File(dir, "profile.jsonl");
        }

        @Override
        public Json envelope() {
            return Session.baseRow("profile");
        }
    }
}
