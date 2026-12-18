package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Lang;
import java.util.ArrayList;
import java.util.List;

/**
 * The Welcome tab's text: what DRT Companion is, where things are and what each module does. Headings start with {@code §b§l},
 * an empty string is a gap. Kept apart from the screen so it can be tested; the key names are passed in (they are rebindable).
 */
final class WelcomeText {

    /** The keys the text names, as the player has them bound. */
    record Keys(String menu, String run, String hud, String dump, String map) {}

    static final List<String> HEADINGS = List.of(
            Lang.get("drtcompanion.welcome.heading.whatItIs"),
            Lang.get("drtcompanion.welcome.heading.whereThingsAre"),
            Lang.get("drtcompanion.welcome.heading.runs"),
            Lang.get("drtcompanion.welcome.heading.augments"),
            Lang.get("drtcompanion.welcome.heading.orbing"),
            Lang.get("drtcompanion.welcome.heading.shopping"),
            Lang.get("drtcompanion.welcome.heading.protection"),
            Lang.get("drtcompanion.welcome.heading.map"),
            Lang.get("drtcompanion.welcome.heading.sharingTheMap"),
            Lang.get("drtcompanion.welcome.heading.hud"),
            Lang.get("drtcompanion.welcome.heading.wiki"),
            Lang.get("drtcompanion.welcome.heading.chats"),
            Lang.get("drtcompanion.welcome.heading.yourDataAnd"));

    static List<String> lines(Keys k) {
        List<String> l = new ArrayList<>();
        section(l, Lang.get("drtcompanion.welcome.heading.whatItIs"));
        l.add(Lang.get("drtcompanion.welcome.whatItIs.1"));
        l.add(Lang.get("drtcompanion.welcome.whatItIs.2"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.whereThingsAre"));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.1", k.menu()));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.2"));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.3"));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.4"));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.5"));
        l.add(Lang.get("drtcompanion.welcome.whereThingsAre.6", k.map(), k.run(), k.hud(), k.dump()));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.runs"));
        l.add(Lang.get("drtcompanion.welcome.runs.1"));
        l.add(Lang.get("drtcompanion.welcome.runs.2"));
        l.add(Lang.get("drtcompanion.welcome.runs.3"));
        l.add(Lang.get("drtcompanion.welcome.runs.4"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.augments"));
        l.add(Lang.get("drtcompanion.welcome.augments.1"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.orbing"));
        l.add(Lang.get("drtcompanion.welcome.orbing.1"));
        l.add(Lang.get("drtcompanion.welcome.orbing.2"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.shopping"));
        l.add(Lang.get("drtcompanion.welcome.shopping.1"));
        l.add(Lang.get("drtcompanion.welcome.shopping.2"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.protection"));
        l.add(Lang.get("drtcompanion.welcome.protection.1"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.map"));
        l.add(Lang.get("drtcompanion.welcome.map.1", k.map()));
        l.add(Lang.get("drtcompanion.welcome.map.2"));
        l.add(Lang.get("drtcompanion.welcome.map.3"));
        l.add(Lang.get("drtcompanion.welcome.map.4"));
        l.add(Lang.get("drtcompanion.welcome.map.5"));
        l.add(Lang.get("drtcompanion.welcome.map.6"));
        l.add(Lang.get("drtcompanion.welcome.map.7"));
        l.add(Lang.get("drtcompanion.welcome.map.8"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.sharingTheMap"));
        l.add(Lang.get("drtcompanion.welcome.sharingTheMap.1"));
        l.add(Lang.get("drtcompanion.welcome.sharingTheMap.2"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.hud"));
        l.add(Lang.get("drtcompanion.welcome.hud.1"));
        l.add(Lang.get("drtcompanion.welcome.hud.2"));
        l.add(Lang.get("drtcompanion.welcome.hud.3"));
        l.add(Lang.get("drtcompanion.welcome.hud.4"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.wiki"));
        l.add(Lang.get("drtcompanion.welcome.wiki.1"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.chats"));
        l.add(Lang.get("drtcompanion.welcome.chats.1"));
        gap(l);
        section(l, Lang.get("drtcompanion.welcome.heading.yourDataAnd"));
        l.add(Lang.get("drtcompanion.welcome.yourDataAnd.1"));
        l.add(Lang.get("drtcompanion.welcome.yourDataAnd.2"));
        return l;
    }

    private static void section(List<String> l, String title) {
        l.add("§b§l" + title);
    }

    private static void gap(List<String> l) {
        l.add("");
    }

    private WelcomeText() {}
}
