package com.drtheory.companion.feature.wiki.model;

import com.drtheory.companion.platform.wiki.WikiEnv;
import java.util.ArrayList;
import java.util.List;

/** The right-hand lines of the wiki's current view. */
public final class WikiContent {

    private WikiContent() {}

    /**
     * @param pw the window's width
     * @param listW the width of the list on the left
     */
    public static List<WikiLine> lines(WikiState st, WikiEnv env, int pw, int listW) {
        List<WikiLine> out = new ArrayList<>();
        WikiPlaceLines places = new WikiPlaceLines(st, env, pw, listW);
        WikiRefLines refs = new WikiRefLines(st, env, pw, listW);
        switch (st.view()) {
            case "regions" -> places.regionLines(out);
            case "tablets" -> places.tabletLines(out);
            case "elites" -> places.eliteLines(out);
            case "dungeons" -> places.dungeonLines(out);
            case "guild" -> new WikiGuildLines(st, env, pw).lines(out);
            case "ranges" -> new WikiRangeLines(st).lines(out);
            case "trinkets" -> refs.trinketLines(out);
            case "orbs" -> refs.orbLines(out);
            case "gather" -> refs.gatherLines(out);
            case "scrolls" -> refs.scrollLines(out);
            case "artifacts" -> refs.artifactLines(out);
            case "faq" -> refs.faqLines(out);
            case "tips" -> refs.tipLines(out);
            default -> {}
        }
        return out;
    }
}
