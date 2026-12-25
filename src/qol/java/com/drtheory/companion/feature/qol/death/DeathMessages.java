package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

/**
 * The owner's death messages ({@code assets/drtcompanion/death/death_messages.json}, verbatim, each with its condition as he wrote it)
 * and the choice of one for a death or a kill. A message holds when every atom of its {@code when} list holds for the
 * {@link DeathContext}; the atoms are listed in the file's {@code _doc}. A death takes a random message among the ones that name a
 * condition and hold, else the one without a condition; a kill, a drop or a level-up takes one that holds, else none. Pure.
 */
public final class DeathMessages {

    public static final String RESOURCE = "/assets/drtcompanion/death/death_messages.json";

    /** What a message is for. */
    public enum On {
        DEATH,
        KILL,
        /** The third success of an enchant streak ({@link EnchantStreak}). */
        ENCHANT,
        /** Gear the player gathered as a fresh drop. */
        DROP,
        /** The player reached a new level. */
        LEVEL
    }

    /**
     * One message.
     *
     * @param line the line of the source notes it comes from
     * @param label the owner's label ("Generic", "PvP", "Rift", ...)
     * @param text the message, as written
     * @param condition the owner's condition text, or null
     * @param when the implemented condition: atoms that must all hold (none = any death)
     */
    public record Message(
            int line, String label, String text, @Nullable String condition, On on, List<String> when) {}

    private static @Nullable List<Message> bundled;

    /** The bundled messages (empty when the file cannot be read). */
    public static synchronized List<Message> bundled() {
        if (bundled == null) bundled = BundledJson.read(RESOURCE, DeathMessages::parse, List.of());
        return bundled;
    }

    /** Reads the file's text; throws when it is not the expected shape. */
    public static List<Message> parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        List<Message> out = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray("messages")) {
            JsonObject o = e.getAsJsonObject();
            JsonArray when = o.getAsJsonArray("when");
            List<String> atoms = new ArrayList<>();
            for (JsonElement a : when) atoms.add(a.getAsString());
            out.add(new Message(
                    o.get("line").getAsInt(),
                    o.get("label").getAsString(),
                    o.get("text").getAsString(),
                    o.get("condition").isJsonNull() ? null : o.get("condition").getAsString(),
                    on(o.get("on").getAsString()),
                    List.copyOf(atoms)));
        }
        return List.copyOf(out);
    }

    private static On on(String name) {
        return switch (name) {
            case "kill" -> On.KILL;
            case "enchant" -> On.ENCHANT;
            case "drop" -> On.DROP;
            case "level" -> On.LEVEL;
            default -> On.DEATH;
        };
    }

    /**
     * The message to show, or null (a kill nothing matches, or no messages). {@code lastLine} is the line shown last: it is not
     * repeated while another message holds.
     */
    public static @Nullable Message pick(
            List<Message> all, On on, DeathContext c, RandomGenerator random, int lastLine) {
        List<Message> specific = new ArrayList<>();
        List<Message> generic = new ArrayList<>();
        for (Message m : all) {
            if (m.on() != on) continue;
            if (m.when().isEmpty()) generic.add(m);
            else if (holds(m, c)) specific.add(m);
        }
        // only a death falls back to a message without a condition; a kill, drop or level-up needs one that holds
        List<Message> from = !specific.isEmpty() ? specific : on == On.DEATH || on == On.ENCHANT ? generic : List.of();
        if (from.isEmpty()) return null;
        if (from.size() > 1) {
            List<Message> others = new ArrayList<>(from);
            others.removeIf(m -> m.line() == lastLine);
            if (!others.isEmpty()) from = others;
        }
        return from.get(random.nextInt(from.size()));
    }

    /** Whether every condition atom of the message holds. */
    public static boolean holds(Message m, DeathContext c) {
        for (String atom : m.when()) if (!atomHolds(atom, c)) return false;
        return true;
    }

    /** Whether an atom is one this code knows (a test pins the bundled file to it). */
    public static boolean known(String atom) {
        String name = atom.indexOf(':') < 0 ? atom : atom.substring(0, atom.indexOf(':'));
        return switch (name) {
            case "everyTenthDeath",
                    "dungeon",
                    "rift",
                    "outpost",
                    "pvp",
                    "namedWeapon",
                    "tier1Killer",
                    "epicDrops",
                    "spear",
                    "pickaxe",
                    "scythe",
                    "mythic" -> atom.equals(name);
            case "at", "atPrefix", "killer", "victimEndsWith" -> atom.length() > name.length() + 1;
            case "kills", "level" ->
                atom.length() > name.length() + 1
                        && atom.substring(name.length() + 1).chars().allMatch(Character::isDigit);
            default -> false;
        };
    }

    private static boolean atomHolds(String atom, DeathContext c) {
        int colon = atom.indexOf(':');
        String name = colon < 0 ? atom : atom.substring(0, colon);
        String arg = colon < 0 ? "" : atom.substring(colon + 1);
        return switch (name) {
            case "everyTenthDeath" -> c.deaths() > 0 && c.deaths() % 10 == 0;
            case "at" -> same(c.region(), arg) || same(c.sub(), arg);
            case "atPrefix" -> startsWith(c.region(), arg) || startsWith(c.sub(), arg);
            case "dungeon" -> c.dungeon();
            case "rift" -> c.rift();
            case "outpost" -> c.outpost();
            case "pvp" -> c.killerIsPlayer();
            case "killer" -> c.killerIsPlayer() && same(c.killer(), arg);
            case "namedWeapon" -> c.killerIsPlayer() && c.weaponNamed();
            case "tier1Killer" -> !c.killerIsPlayer() && c.killer() != null && c.killerTier() == 1;
            case "epicDrops" -> c.epicDrops();
            case "spear" -> c.spear();
            case "pickaxe" -> c.pickaxe();
            case "scythe" -> c.scythe();
            case "kills" -> known(atom) && c.kills() == Integer.parseInt(arg);
            case "level" -> known(atom) && c.level() == Integer.parseInt(arg);
            case "mythic" -> c.mythicDrop();
            case "victimEndsWith" ->
                c.victim() != null && c.victim().toLowerCase(Locale.ROOT).endsWith(arg.toLowerCase(Locale.ROOT));
            default -> false;
        };
    }

    private static boolean same(@Nullable String a, String b) {
        return a != null && a.equalsIgnoreCase(b);
    }

    private static boolean startsWith(@Nullable String a, String prefix) {
        return a != null && a.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT));
    }

    private DeathMessages() {}
}
