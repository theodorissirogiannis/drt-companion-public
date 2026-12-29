package com.drtheory.companion.feature.orbtools;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.feature.orbing.OrbToolsHook;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;

/** The Sample page of the orbing panel: the orb, the count, Start / Stop, the progress and the file's totals for the marked item. */
final class OrbToolsImpl implements OrbToolsHook.Tools {

    /** How many bonus types the summary lists. */
    static final int TOP = 12;

    private static final String ORB = "smp:orb:", COUNT = "smp:count", ITEM = "smp:item:", RUN = "smp:run";

    private final SampleLog log;
    private final OrbToolsHook.Sampler smp = OrbToolsHook.sampler();

    OrbToolsImpl(SampleLog log) {
        this.log = log;
    }

    @Override
    public List<UiNode> page() {
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Title.of("§lSAMPLE §8(maintainer)"));
        boolean running = smp.running();
        List<UiNode> orbs = new ArrayList<>();
        List<String> labels = smp.orbs();
        for (int i = 0; i < labels.size(); i++)
            orbs.add(new UiNode.Button(
                    ORB + i, Component.literal((i == smp.orb() ? "§f" : running ? "§8" : "§7") + labels.get(i))));
        c.add(new UiNode.Grid(orbs.size(), orbs));
        c.add(UiNode.Line.of("§7Orbs held", "§f" + smp.held()));
        c.add(new UiNode.Field(COUNT, countState()).withHint(Component.literal("how many orbs")));
        List<OrbToolsHook.QueueItem> queue = smp.queue();
        if (queue.size() > 1) {
            c.add(UiNode.Title.of("§lCOUNT PER ITEM §8(empty = the count above)"));
            for (int i = 0; i < queue.size(); i++) {
                OrbToolsHook.QueueItem e = queue.get(i);
                c.add(UiNode.Line.of((i == 0 ? "§a" : "§7") + (i + 1) + ". §f" + e.name(), ""));
                c.add(new UiNode.Field(ITEM + i, itemCountState(e.dupe())).withHint(Component.literal("orbs")));
            }
        }
        c.add(new UiNode.Button(RUN, Component.literal(running ? "§cStop" : "Start sample")));
        if (smp.queueOn()) c.add(UiNode.Line.of("§7Item", "§f" + smp.queueIndex() + " / " + smp.queueTotal()));
        c.add(UiNode.Line.of("§7Progress", "§f" + smp.done() + " / " + smp.total()));
        c.addAll(summary());
        return c;
    }

    /** The file's totals for the marked item's kind, tier and rarity. */
    List<UiNode> summary() {
        List<UiNode> c = new ArrayList<>();
        OrbToolsHook.Item item = smp.markedItem();
        c.add(UiNode.Title.of("§lIN THE FILE"));
        if (item == null) {
            c.add(UiNode.Line.of("§8Mark a weapon or armour piece", ""));
            return c;
        }
        SampleLog.Totals t = log.totals(item);
        c.add(UiNode.Line.of(
                "§f" + item.kind() + " T" + item.tier(), "§7" + item.rarity().toLowerCase(Locale.ROOT)));
        if (log.loading()) {
            c.add(UiNode.Line.of("§8Reading the file…", ""));
            return c;
        }
        for (int i = 0; i < smp.orbs().size(); i++)
            c.add(UiNode.Line.of("§7" + smp.orbs().get(i) + " rolls", "§f" + t.rows(smp.orbName(i))));
        if ("ALTERATION".equals(smp.orbName(smp.orb()))) {
            int rows = t.alterationRows();
            c.add(UiNode.Title.of("§lALTERATION TYPES"));
            for (Map.Entry<String, Integer> e : t.topTypes(TOP))
                c.add(UiNode.Line.of(
                        "§f" + StatNames.label("dr:" + e.getKey()),
                        "§7" + e.getValue() + " §8" + share(e.getValue(), rows)));
        }
        return c;
    }

    /** {@code part} of {@code whole} as a percentage with one digit ({@code 12.5%}); empty for no rolls. */
    static String share(int part, int whole) {
        return whole <= 0 ? "" : String.format(Locale.ROOT, "%.1f%%", 100.0 * part / whole);
    }

    private UiNode.FieldState itemCountState(String dupe) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return smp.countTextFor(dupe);
            }

            @Override
            public void set(String t) {
                smp.setCountFor(dupe, t);
            }
        };
    }

    private UiNode.FieldState countState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return smp.countText();
            }

            @Override
            public void set(String t) {
                smp.setCountText(t);
            }
        };
    }

    @Override
    public boolean press(String key) {
        if (key.equals(RUN)) {
            if (smp.running()) smp.stop();
            else smp.start();
            return true;
        }
        if (key.startsWith(ORB)) {
            smp.setOrb(Integer.parseInt(key.substring(ORB.length())));
            return true;
        }
        return key.equals(COUNT) || key.startsWith(ITEM);
    }

    @Override
    public void record(OrbToolsHook.Sample sample) {
        log.record(sample);
    }
}
