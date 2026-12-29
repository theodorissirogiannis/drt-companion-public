package com.drtheory.companion.feature.capture.finds;

import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.domain.profile.ProfileReading.Page;
import com.drtheory.companion.core.domain.profile.ProfileRows;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.platform.stats.PlayerProfile;
import java.io.File;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * {@code capture/profile.jsonl}: one row per Profile page reading, only when the page differs from the last row written for the
 * same character and page (timed buffs and totals do not count, see {@link ProfileRows#changeKey}). The first reading of a page in a
 * session is written, as the file is not read back. Rows are written only while "Save runs to disk" is on. It also keeps the newest
 * reading of each page per character as the {@link PlayerProfile} service. Not thread-safe: call it from the client thread.
 */
public final class ProfileLog implements PlayerProfile {

    /** What the log needs from the game; the tests supply their own. */
    public interface Env {
        /** The current character's key, null while there is no player. */
        @Nullable
        String character();

        /** Whether rows may be written ("Save runs to disk"). */
        boolean saving();

        /** The log file, null while there is no data folder. */
        @Nullable
        File file();

        /** The envelope of a row ({@code Session.baseRow("profile")}). */
        Json envelope();
    }

    private final Env env;
    private final Map<String, Map<Page, ProfileReading>> latest = new HashMap<>();
    private final Map<String, Map<Page, String>> written = new HashMap<>();

    public ProfileLog(Env env) {
        this.env = env;
    }

    /** A Profile page was read. */
    public void onReading(ProfileReading r) {
        String key = env.character();
        if (key == null) return;
        latest.computeIfAbsent(key, k -> new EnumMap<>(Page.class)).put(r.page(), r);
        if (r.page() == Page.SHARDS) return; // the shard only names the character's key
        File file = env.file();
        if (!env.saving() || file == null) return;
        String change = ProfileRows.changeKey(r);
        Map<Page, String> last = written.computeIfAbsent(key, k -> new EnumMap<>(Page.class));
        if (change.equals(last.get(r.page()))) return;
        last.put(r.page(), change);
        file.getParentFile().mkdirs();
        Jsonl.append(
                file.toPath(),
                env.envelope()
                        .put("v", ProfileRows.ROWS.current())
                        .put("character", key)
                        .raw("reading", ProfileRows.body(r).toString())
                        .toString());
    }

    @Override
    public @Nullable ProfileReading latest(Page page) {
        String key = env.character();
        Map<Page, ProfileReading> m = key == null ? null : latest.get(key);
        return m == null ? null : m.get(page);
    }
}
