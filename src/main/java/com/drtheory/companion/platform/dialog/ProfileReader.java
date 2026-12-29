package com.drtheory.companion.platform.dialog;

import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.domain.profile.ProfileReading.Page;
import com.drtheory.companion.core.domain.profile.ProfileText;
import com.drtheory.companion.core.domain.profile.SkillNode;
import com.drtheory.companion.core.domain.profile.StatLine;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.input.Inputs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reads the Profile menu (L): when a dialog titled {@code Profile}, {@code Profile > Skill Tree}, {@code Profile > Trinkets} or
 * {@code Profile > Shards} is shown, its hover texts become a {@link ProfileReading} dispatched as a core input. Other
 * Profile pages are ignored. Subscribe with {@link #register}.
 */
public final class ProfileReader {

    private static final String TITLE = "Profile";

    /** The skill-node names of the last tree read, so a stat's source named by one is a passive. */
    private static volatile Set<String> passives = Set.of();

    private ProfileReader() {}

    /** Starts reading every dialog shown. */
    public static void register() {
        DialogState.onShown(ProfileReader::onShown);
    }

    /** A dialog was read: dispatches the reading when it is a Profile page. */
    static void onShown(DialogState.Shown s) {
        ProfileReading r = read(Strip.strip(s.title()).trim(), s.hovers(), s.visible());
        if (r != null) Inputs.dispatch(r);
    }

    /** The reading of a dialog with this title, hover texts and visible text, or null when it is not a Profile page we take. */
    static @Nullable ProfileReading read(String title, List<String> hovers, String visible) {
        Page page = pageOf(title);
        if (page == null) return null;
        List<StatLine> stats = new ArrayList<>();
        List<SkillNode> nodes = new ArrayList<>();
        String classTree = "";
        String tree = "";
        Shard shard = null;
        switch (page) {
            case OVERVIEW -> {
                for (String h : hovers) {
                    StatLine l = ProfileText.isStat(h) ? ProfileText.stat(h, passives) : null;
                    if (l != null) stats.add(l);
                }
            }
            case SKILL_TREE -> {
                for (String h : hovers) {
                    ProfileText.TreeHeader t = ProfileText.treeHeader(h);
                    if (t != null) {
                        tree = t.name();
                        if (t.mine()) classTree = t.name();
                        continue;
                    }
                    SkillNode n = ProfileText.isSkillNode(h) ? ProfileText.skillNode(h) : null;
                    if (n != null) nodes.add(n.inTree(tree));
                }
                Set<String> names = new HashSet<>();
                for (SkillNode n : nodes) if (n.kind() == SkillNode.Kind.PASSIVE) names.add(n.name());
                if (!names.isEmpty()) passives = Set.copyOf(names);
            }
            case SHARDS -> {
                for (String h : hovers) {
                    Shard sh = ProfileText.currentShard(h);
                    if (sh != null) shard = sh;
                }
            }
            case TRINKETS -> {}
        }
        List<ProfileReading.TrinketSlot> trinkets = page == Page.TRINKETS ? ProfileText.trinkets(visible) : List.of();
        return new ProfileReading(page, stats, nodes, trinkets, classTree, shard);
    }

    private static @Nullable Page pageOf(String title) {
        return switch (title) {
            case TITLE -> Page.OVERVIEW;
            case TITLE + " > Skill Tree" -> Page.SKILL_TREE;
            case TITLE + " > Trinkets" -> Page.TRINKETS;
            case TITLE + " > Shards" -> Page.SHARDS;
            default -> null;
        };
    }
}
