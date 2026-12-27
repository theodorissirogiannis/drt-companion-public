package com.drtheory.companion.core.skills;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The 1 to 2 letter tag each skill-tree passive wears on its class icon in the HUD's icon form (all passives of a class share
 * that class's icon). Tags are unique within a class: derived from the node name ("Analysis" An, "Soul Harvest" SH), the next
 * candidate when one is taken, with {@link #OVERRIDES} for the nodes whose derived tag reads badly. Pure.
 */
public final class PassiveTags {

    private PassiveTags() {}

    /** Hand-picked tags that win over the derived ones (node name to tag). */
    private static final Map<String, String> OVERRIDES = Map.of("Adroitness", "Ao");

    private static final class Holder {
        static final Map<String, String> TAGS = build(Passives.rowNames(), SkillCatalog::classOf);
    }

    /** The tag of passive {@code name}; its first two letters for a name the passive rows do not list. */
    public static String of(String name) {
        String t = Holder.TAGS.get(name);
        return t != null ? t : derived(name, 0);
    }

    /** The tags of {@code names}, unique per class as {@code classOf} gives it (null class: one shared group). */
    static Map<String, String> build(List<String> names, java.util.function.Function<String, String> classOf) {
        Map<String, Set<String>> used = new HashMap<>();
        Map<String, String> out = new HashMap<>();
        for (String n : names) {
            String c = classOf.apply(n);
            Set<String> taken = used.computeIfAbsent(c == null ? "" : c, k -> new HashSet<>());
            String o = OVERRIDES.get(n);
            if (o != null) {
                taken.add(o);
                out.put(n, o);
            }
        }
        for (String n : names) {
            if (out.containsKey(n)) continue;
            String c = classOf.apply(n);
            Set<String> taken = used.get(c == null ? "" : c);
            String tag = null;
            for (int i = 0; i < 40 && tag == null; i++) {
                String cand = derived(n, i);
                if (!cand.isEmpty() && taken.add(cand)) tag = cand;
            }
            out.put(n, tag == null ? derived(n, 0) : tag);
        }
        return out;
    }

    /** The {@code attempt}th candidate: word initials first (multi-word names), then the first letter with a later one. */
    static String derived(String name, int attempt) {
        List<String> words = new ArrayList<>();
        for (String w : name.split("[^A-Za-z]+")) if (!w.isEmpty() && !w.equalsIgnoreCase("the")) words.add(w);
        if (words.isEmpty()) return "";
        String first = words.get(0);
        String lower = first.toLowerCase(Locale.ROOT);
        String head = first.substring(0, 1).toUpperCase(Locale.ROOT);
        int a = attempt;
        if (words.size() > 1) {
            if (a == 0) return head + words.get(1).substring(0, 1).toUpperCase(Locale.ROOT);
            a--;
        }
        if (lower.length() < 2) return head;
        int idx = 1 + a;
        if (idx < lower.length()) return head + lower.charAt(idx);
        return head + (char) ('a' + (idx - lower.length()) % 26);
    }
}
