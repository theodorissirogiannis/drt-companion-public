package com.drtheory.companion.feature.hud.nameplates;

import com.drtheory.companion.core.combat.PlateGlyphs;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.TargetAilments;
import com.drtheory.companion.core.skills.SkillTree;
import com.drtheory.companion.core.skills.TargetNodes;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.session.SharedAilments;
import com.drtheory.companion.platform.session.SkillStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * The class icon of a conditional damage node on a target's plate, like DR's ailment icons, while the node applies to that target and
 * the player has it: Frenzy (Warrior) below 20 % HP, Cull The Weak (Reaver) on a slowed target, Potency (Rogue) on a poisoned one.
 * The facts come from the plate: its health cells, its effect icons ("slowness", "poison") and DR's ailment glyphs U+F301 (Chill,
 * which slows) and U+F303 (Poison), and your own slow, chill and poison notices on the target of the last 8 s (the core's
 * {@code TargetAilments}, fed by the combat module), for a plate that does not show them.
 * <p>
 * On DR's own plate (the cards off, or a plate without a health line) the icons are spliced into the laid-out text; vanilla keeps
 * that layout until DR changes the text, so a change of the current target lays the plates of the old and the new one out again
 * ({@link #target}). On a card ({@link NameplateBars}) they are drawn after or before the effect icons.
 */
public final class PlateIcons {

    /** What a plate says about its target: its HP share (1 when unknown) and its ailments. */
    record Facts(float hpFraction, boolean slowed, boolean poisoned) {
        static final Facts NONE = new Facts(1F, false, false);

        boolean lowHp() {
            return holds(TargetNodes.FRENZY);
        }

        boolean holds(TargetNodes n) {
            return n.holds(hpFraction, slowed, poisoned);
        }
    }

    private static @Nullable Entity last;

    private PlateIcons() {}

    /** The plate's facts: {@code text} is the plate's flat text (DR's ailment glyphs live there, not in {@code pl}). */
    static Facts facts(DrHudText.@Nullable Plate pl, String text) {
        return facts(pl, text, null, 0);
    }

    /**
     * The plate's facts, and your own notices of the last few seconds on {@code target} (the entity's UUID string, or null) from the
     * ailments the core shares: your slow or chill, or your poison, counts when the plate shows none.
     */
    static Facts facts(DrHudText.@Nullable Plate pl, String text, @Nullable String target, long now) {
        if (pl == null) return Facts.NONE;
        float hp = pl.hasHealth() && pl.cells > 0 ? pl.filled / (float) pl.cells : 1F;
        TargetAilments mine = SharedAilments.get();
        boolean slow = PlateGlyphs.shows(text, Proc.OUT_CHILL)
                || hasEffect(pl, "slowness")
                || (target != null && mine.hasAny(target, now, Proc.OUT_SLOW, Proc.OUT_CHILL));
        boolean poison = PlateGlyphs.shows(text, Proc.OUT_POISON)
                || hasEffect(pl, "poison")
                || (target != null && mine.has(target, Proc.OUT_POISON, now));
        return new Facts(hp, slow, poison);
    }

    private static boolean hasEffect(DrHudText.Plate pl, String name) {
        for (DrHudText.Effect e : pl.effects) if (e.name.equals(name)) return true;
        return false;
    }

    /** The nodes whose condition holds and that {@code on} lets through, in display order. */
    static List<TargetNodes> applying(Facts f, Predicate<TargetNodes> on) {
        List<TargetNodes> out = new ArrayList<>();
        for (TargetNodes n : TargetNodes.values()) if (f.holds(n) && on.test(n)) out.add(n);
        return out;
    }

    /** The class icons for the plate of {@code vehicle}, per the settings and the player's chosen nodes; empty for none. */
    static List<Component> icons(@Nullable Entity vehicle, DrHudText.@Nullable Plate pl, String text) {
        if (pl == null || !HudSettings.PLATE_ICONS.get()) return List.of();
        if (!HudSettings.PLATE_ICONS_ALL.get() && (vehicle == null || vehicle != MobHealthHud.shown()))
            return List.of();
        List<TargetNodes> nodes = applying(
                facts(pl, text, vehicle == null ? null : vehicle.getUUID().toString(), System.currentTimeMillis()),
                PlateIcons::wanted);
        List<Component> out = new ArrayList<>();
        for (TargetNodes n : nodes) {
            Component c = DrHudText.classIcon(n.cls());
            if (c != null) out.add(c);
        }
        return out;
    }

    /** The icons for the card of {@code e} (its plate {@code pl}); the flat text of the plate is read from the entity. */
    static List<Component> cardIcons(Entity e, DrHudText.Plate pl) {
        if (!HudSettings.PLATE_ICONS.get()) return List.of();
        String text = "";
        for (Entity p : e.getPassengers())
            if (p instanceof Display.TextDisplay td) {
                String s = Displays.text(td).getString();
                if (s.indexOf('\n') >= 0 || text.isEmpty()) text = s;
            }
        return icons(e, pl, text);
    }

    private static boolean wanted(TargetNodes n) {
        boolean on = switch (n) {
            case FRENZY -> HudSettings.PLATE_ICON_FRENZY.get();
            case CULL -> HudSettings.PLATE_ICON_CULL.get();
            case POTENCY -> HudSettings.PLATE_ICON_POTENCY.get();
        };
        if (!on) return false;
        SkillTree.Node tree = SkillStore.node(n.node());
        return tree != null && tree.isTaken();
    }

    /** Whether the icons come before DR's own icons. */
    static boolean first() {
        return HudSettings.PLATE_ICONS_FIRST.get();
    }

    /**
     * The current target is {@code now}. Vanilla lays a plate's text out once and keeps it until DR changes it, so the plates that
     * gain or lose their icons with the target are laid out again here.
     */
    public static void target(@Nullable Entity now) {
        if (now == last) return;
        Entity before = last;
        last = now;
        if (HudSettings.PLATE_ICONS_ALL.get() || !HudSettings.PLATE_ICONS.get()) return;
        relayout(before);
        relayout(now);
    }

    private static void relayout(@Nullable Entity e) {
        if (e == null || e.isRemoved()) return;
        for (Entity p : e.getPassengers()) if (p instanceof Display.TextDisplay td) Displays.relayout(td);
    }

    /** Forgets the target (a world change). */
    public static void reset() {
        last = null;
    }

    /**
     * {@code text} with {@code icons} spliced in: before the first or after the last of DR's ailment glyphs (U+F300..U+F305) of
     * the text, or at the end of its first line when it has none.
     */
    static Component splice(Component text, List<Component> icons, boolean first) {
        if (icons.isEmpty()) return text;
        String flat = text.getString();
        int lo = -1, hi = -1;
        for (int i = 0; i < flat.length(); i++) {
            char c = flat.charAt(i);
            if (PlateGlyphs.isAilment(c)) {
                if (lo < 0) lo = i;
                hi = i + 1;
            }
        }
        boolean own = lo >= 0;
        int at = own ? (first ? lo : hi) : flat.indexOf('\n') >= 0 ? flat.indexOf('\n') : flat.length();
        MutableComponent group = Component.empty();
        if (!own) group.append(Component.literal(" "));
        for (Component c : icons) group.append(c);
        MutableComponent out = Component.empty();
        int[] pos = {0};
        boolean[] done = {false};
        text.visit(
                (Style style, String s) -> {
                    int from = pos[0], to = from + s.length();
                    pos[0] = to;
                    if (done[0] || at >= to) {
                        out.append(Component.literal(s).setStyle(style));
                        return Optional.empty();
                    }
                    int k = at - from; // at >= from: the earlier segments all ended at or before it // at >= from: the
                    // earlier segments all ended at or before it
                    if (k > 0) out.append(Component.literal(s.substring(0, k)).setStyle(style));
                    out.append(group);
                    if (k < s.length())
                        out.append(Component.literal(s.substring(k)).setStyle(style));
                    done[0] = true;
                    return Optional.empty();
                },
                Style.EMPTY);
        if (!done[0]) out.append(group);
        return out;
    }
}
