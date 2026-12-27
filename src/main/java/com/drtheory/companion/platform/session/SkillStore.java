package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.StateFile;
import com.drtheory.companion.core.skills.SkillCatalog;
import com.drtheory.companion.core.skills.SkillTree;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * The skill tree as last read, per character and class tree, in {@code state/player.json}:
 * {@code skilltree.<character>.<Tree>.<node>} = {@code level|max|current}, and {@code skilltree.<character>} = the player's
 * class tree as that dialog last said it (the tab marked "Your class."). Opening "Profile &gt; Skill Tree" (and each tree in it) refreshes the nodes it
 * shows. {@link #node} answers from the player's class tree only: the nodes of another tree are not the player's passives. The
 * class is the one the tab list shows now: an account with several characters keeps one stored "your class" for all of them,
 * and the last tree dialog read may have been another character's.
 */
public final class SkillStore {

    private static final String PREFIX = "skilltree.";
    /** Before the nodes were kept per tree: {@code skills.<character>.<node>}, all trees mixed. Dropped when seen. */
    private static final String OLD_PREFIX = "skills.";

    private static String loadedFor = "";
    private static final Map<String, SkillTree.Node> NODES = new HashMap<>();

    private SkillStore() {}

    /** A dialog was read: when it is the skill tree, its nodes are kept under the tree it shows. */
    public static void onDialog(DialogState.Shown s) {
        if (!SkillTree.TITLE.equals(Strip.strip(s.title()).trim())) return;
        List<SkillTree.Hover> hovers = s.clicks().stream()
                .map(c -> new SkillTree.Hover(c.hover(), c.hoverRgb()))
                .toList();
        String who = character();
        if (who.isEmpty()) return;
        SkillTree.Tabs tabs =
                SkillTree.tabs(hovers.stream().map(SkillTree.Hover::text).toList());
        store(GameState.player(), who, tabs, SkillTree.read(hovers));
        loadedFor = ""; // read again on the next lookup
    }

    /** Keeps {@code read} under the tree {@code tabs} shows (nothing when it shows none) and the player's class tree. */
    static void store(StateFile f, String who, SkillTree.Tabs tabs, Map<String, SkillTree.Node> read) {
        if (tabs.mine() != null) f.setString(PREFIX + who, tabs.mine());
        if (tabs.shown() == null || read.isEmpty()) return;
        for (SkillTree.Node n : read.values())
            f.setString(
                    PREFIX + who + "." + tabs.shown() + "." + n.name(), n.level() + "|" + n.max() + "|" + n.current());
    }

    /** The player's node of that name in their class tree, or null when that tree was never read or has no such node. */
    public static SkillTree.@Nullable Node node(String name) {
        String who = character();
        String cls = liveClass();
        String key = who + "|" + cls;
        if (!key.equals(loadedFor)) {
            NODES.clear();
            NODES.putAll(load(GameState.player(), who, cls));
            loadedFor = key;
        }
        return NODES.get(name);
    }

    /** The nodes of {@code who}'s class tree; entries of the old mixed layout are removed. */
    static Map<String, SkillTree.Node> load(StateFile f, String who) {
        return load(f, who, "");
    }

    /** The nodes of {@code who}'s tree of class {@code cls} (the stored class tree when {@code cls} is empty). */
    static Map<String, SkillTree.Node> load(StateFile f, String who, String cls) {
        Map<String, SkillTree.Node> out = new HashMap<>();
        Map<String, String> all = f.strings();
        for (String k : all.keySet()) if (k.startsWith(OLD_PREFIX + who + ".")) f.remove(k);
        String tree = cls.isEmpty() ? all.get(PREFIX + who) : cls;
        if (tree == null || tree.isEmpty()) return out;
        String start = PREFIX + who + "." + tree + ".";
        for (Map.Entry<String, String> e : all.entrySet()) {
            if (!e.getKey().startsWith(start)) continue;
            String name = e.getKey().substring(start.length());
            String[] p = e.getValue().split("\\|", 3);
            try {
                out.put(
                        name,
                        new SkillTree.Node(
                                name, Integer.parseInt(p[0]), Integer.parseInt(p[1]), p.length > 2 ? p[2] : ""));
            } catch (RuntimeException bad) {
                // a hand-edited entry: left out
            }
        }
        return out;
    }

    /** Whether the player chose the skill modifier {@code name} in their class tree (false when it was never read). */
    public static boolean chosen(String name) {
        SkillTree.Node n = node(name);
        return n != null && n.isModifierChosen();
    }

    /** On disconnect: read again for whoever joins next. */
    public static void reset() {
        loadedFor = "";
        NODES.clear();
    }

    /** The class the tab list shows now ("Rogue"), empty before it is read. */
    private static String liveClass() {
        DrBarsState.Player p = DrBarsState.player();
        return p == null || p.cls == null || !SkillCatalog.CLASSES.contains(p.cls) ? "" : p.cls;
    }

    private static String character() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.player == null ? "" : mc.player.getName().getString();
    }
}
