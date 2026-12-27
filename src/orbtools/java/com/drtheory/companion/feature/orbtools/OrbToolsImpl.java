package com.drtheory.companion.feature.orbtools;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.feature.orbing.OrbSample;
import com.drtheory.companion.feature.orbing.OrbToolsHook;
import com.drtheory.companion.feature.orbing.model.MarkQueue;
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

    OrbToolsImpl(SampleLog log) {
        this.log = log;
    }

    @Override
    public List<UiNode> page() {
        List<UiNode> c = new ArrayList<>();
        c.add(UiNode.Title.of("§lSAMPLE §8(maintainer)"));
        boolean running = OrbSample.running();
        List<UiNode> orbs = new ArrayList<>();
        for (OrbSample.Orb o : OrbSample.Orb.values())
            orbs.add(new UiNode.Button(
                    ORB + o.ordinal(),
                    Component.literal((o == OrbSample.orb() ? "§f" : running ? "§8" : "§7") + o.label)));
        c.add(new UiNode.Grid(orbs.size(), orbs));
        c.add(UiNode.Line.of("§7Orbs held", "§f" + OrbSample.held()));
        c.add(new UiNode.Field(COUNT, countState()).withHint(Component.literal("how many orbs")));
        List<MarkQueue.Entry> queue = OrbSample.queue();
        if (queue.size() > 1) {
            c.add(UiNode.Title.of("§lCOUNT PER ITEM §8(empty = the count above)"));
            for (int i = 0; i < queue.size(); i++) {
                MarkQueue.Entry e = queue.get(i);
                c.add(UiNode.Line.of((i == 0 ? "§a" : "§7") + (i + 1) + ". §f" + e.name(), ""));
                c.add(new UiNode.Field(ITEM + i, itemCountState(e.dupe())).withHint(Component.literal("orbs")));
            }
        }
        c.add(new UiNode.Button(RUN, Component.literal(running ? "§cStop" : "Start sample")));
        if (OrbSample.queueOn())
            c.add(UiNode.Line.of("§7Item", "§f" + OrbSample.queueIndex() + " / " + OrbSample.queueTotal()));
        c.add(UiNode.Line.of("§7Progress", "§f" + OrbSample.done() + " / " + OrbSample.total()));
        c.addAll(summary());
        return c;
    }

    /** The file's totals for the marked item's kind, tier and rarity. */
    List<UiNode> summary() {
        List<UiNode> c = new ArrayList<>();
        OrbToolsHook.Item item = OrbSample.markedItem();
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
        for (OrbSample.Orb o : OrbSample.Orb.values())
            c.add(UiNode.Line.of("§7" + o.label + " rolls", "§f" + t.rows(o.name())));
        if (OrbSample.orb() == OrbSample.Orb.ALTERATION) {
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

    private static UiNode.FieldState itemCountState(String dupe) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return OrbSample.countTextFor(dupe);
            }

            @Override
            public void set(String t) {
                OrbSample.setCountFor(dupe, t);
            }
        };
    }

    private static UiNode.FieldState countState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return OrbSample.countText();
            }

            @Override
            public void set(String t) {
                OrbSample.setCountText(t);
            }
        };
    }

    @Override
    public boolean press(String key) {
        if (key.equals(RUN)) {
            if (OrbSample.running()) OrbSample.stop();
            else OrbSample.start();
            return true;
        }
        if (key.startsWith(ORB)) {
            OrbSample.setOrb(OrbSample.Orb.values()[Integer.parseInt(key.substring(ORB.length()))]);
            return true;
        }
        return key.equals(COUNT) || key.startsWith(ITEM);
    }

    @Override
    public void record(OrbToolsHook.Sample sample) {
        log.record(sample);
    }
}
