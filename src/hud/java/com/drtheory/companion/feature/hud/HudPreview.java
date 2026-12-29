package com.drtheory.companion.feature.hud;

import com.drtheory.companion.feature.hud.objectives.api.EventObjectives;
import com.drtheory.companion.hud.HudVisibility;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;

/**
 * The sample data the HUD elements draw in Preview mode ({@link HudVisibility#PREVIEW}) and in the Move HUD editor: what DR's objectives
 * panel, enemy card and party frame look like with realistic content, so layout and position can be checked without the real event.
 * Pure data; built fresh on every call (the timers count from {@code now}).
 */
public final class HudPreview {

    /** A named elite's health card. */
    public record Boss(String name, int level, float fraction, int hp) {}

    /**
     * Objectives, one entry per bar of the stack: Headhunter, Hot Zone 23m 10s Frozen North, Conquest 9m Frostspire Peak (with the next one),
     * a named elite 1/1 and a Rift Tear. (The dungeon bar only shows in a real dungeon.)
     */
    public static DrPanels.Panel objectives(long now) {
        DrPanels.Panel p = new DrPanels.Panel();
        p.objectives = true;
        DrPanels.Objective head = new DrPanels.Objective();
        head.title = "Headhunter";
        head.icon = "diamond";
        head.rows.add(new Object[] {"frac", "Resources", 3L, 5L});
        p.goals.add(head);
        p.goals.add(EventObjectives.timed("Hot Zone", 23 * 60 + 10, "Frozen North", now));
        DrPanels.Objective con = EventObjectives.conquestTimer("Frostspire Peak", 9 * 60, now);
        con.rows.add(new Object[] {"timer", "", 5 * 3600L + 39 * 60, now, "Next conquest in"});
        p.goals.add(con);
        DrPanels.Objective elite = new DrPanels.Objective();
        elite.title = "Mitsuki, The Dominator";
        elite.icon = "skull";
        elite.rows.add(new Object[] {"frac", "Spawn", 1L, 1L});
        p.goals.add(elite);
        DrPanels.Objective rift = new DrPanels.Objective();
        rift.title = "Rift Tear";
        rift.rows.add(new Object[] {"timer", "", 14 * 60L + 39, now});
        rift.rows.add(new Object[] {"frac", "Wave", 1L, 5L});
        rift.rows.add(new Object[] {"text", "Minions Left: 5"});
        p.goals.add(rift);
        return p;
    }

    /** A named elite at about 60 % health. */
    public static Boss boss() {
        return new Boss("Mitsuki, The Dominator", 45, 0.6F, 15120);
    }

    /** Party: three members with classes (weapon icons), levels and health. */
    public static DrPanels.Panel party() {
        DrPanels.Panel p = new DrPanels.Panel();
        p.party = true;
        p.size = 3;
        p.max = 15;
        p.bonus = "+6% loot";
        p.members.add(member("Leader", "golden_sword", 105, 25240, 100, true, false));
        DrPanels.Member archer = member("Archer", "golden_axe", 98, 14032, 56, false, true);
        archer.distance = 86; // shows the direction arrow
        archer.arrow = 1;
        p.members.add(archer);
        p.members.add(member("Healer", "golden_hoe", 101, 6310, 18, false, false));
        return p;
    }

    private static DrPanels.Member member(
            String name, String weapon, int level, int hp, int pct, boolean leader, boolean combat) {
        DrPanels.Member m = new DrPanels.Member();
        m.name = name;
        m.weapon = weapon;
        m.level = level;
        m.hp = hp;
        m.track = 100;
        m.health = pct;
        m.leader = leader;
        m.combat = combat;
        return m;
    }

    private HudPreview() {}
}
