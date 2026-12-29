package com.drtheory.companion.feature.hud.nameplates;

import com.drtheory.companion.core.text.Nameplate;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.feature.hud.status.api.StatusHud;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.hudtext.parse.PlateRules;
import com.drtheory.companion.platform.session.PlayerState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Party and guild members' names (3.1.2 H2, H3). A player whose name is in DR's party frame is a party member (purple); a player whose
 * plate tag is the tag of the player's own guild is a guild member (cyan); the party wins when both apply. The colour replaces the name's
 * <em>lawful</em> grey only: a neutral (yellow) or chaotic (red) member keeps that alignment colour on the name,
 * and the guild tag is never touched. Pure except for {@link #party} / {@link #guild}, which read the HUD's live state.
 *
 * <p>DR's plate first line is "[TAG] Name [Lv 105 ROG]" with the tag in the guild's colour and the name in the alignment colour (grey
 * lawful, yellow neutral, red chaotic; {@link #identity}).
 */
public final class PartyNames {

    /** Who a player is to the viewer. */
    public enum Kind {
        NONE,
        PARTY,
        GUILD
    }

    /** The name colours: the legacy purple and cyan of the party frame's heading and the guild chat window. */
    public static final int PARTY_RGB = 0xFF55FF, GUILD_RGB = 0x55FFFF;

    /** What a plate's first line says: the guild tag (null = none), the name, its colour (-1 = none) and the name's char range in the line. */
    public record Identity(String tag, String name, int nameRgb, int start, int end) {}

    /**
     * The identity a plate's first line gives (no health line needed), or null when it is no player plate. A mob's plate has no class tag
     * ("Red Wizard [Lv 72]"), so a plate counts as a player's only with one.
     */
    public static Identity identity(Component text) {
        if (text == null) return null;
        StringBuilder first = new StringBuilder();
        List<Integer> rgb = new ArrayList<>();
        boolean[] done = {false};
        text.visit(
                (Style style, String s) -> {
                    if (done[0]) return java.util.Optional.empty();
                    TextColor c = style.getColor();
                    for (int i = 0; i < s.length(); i++) {
                        char ch = s.charAt(i);
                        if (ch == '\n') {
                            done[0] = true;
                            break;
                        }
                        first.append(ch);
                        rgb.add(c == null ? -1 : c.getValue());
                    }
                    return java.util.Optional.empty();
                },
                Style.EMPTY);
        return identity(first.toString(), rgb);
    }

    /** {@link #identity(Component)} from the first line's text and the colour of each char (-1 = none). */
    static Identity identity(String line, List<Integer> rgb) {
        Nameplate np = Nameplate.parseClean(line);
        if (np == null || !np.isPlayer() || np.name().isBlank()) return null;
        int start = np.nameAt(), end = np.nameEnd();
        int c = start < rgb.size() ? rgb.get(start) : -1;
        return new Identity(np.guild(), np.name(), c, start, end);
    }

    /** Whether {@code name} is one of the party's. DR cuts names in a big party's compact frame ("Frostspi."), a cut name matches by its prefix. */
    public static boolean inParty(String name, Collection<String> members) {
        if (name == null || name.isEmpty()) return false;
        for (String m : members) {
            if (m == null || m.isEmpty()) continue;
            if (m.equalsIgnoreCase(name)) return true;
            if (m.endsWith(".")) {
                String cut = m.substring(0, m.length() - 1);
                if (!cut.isEmpty() && name.toLowerCase(Locale.ROOT).startsWith(cut.toLowerCase(Locale.ROOT)))
                    return true;
            }
        }
        return false;
    }

    /** Who {@code name} with plate tag {@code tag} is: party first, then the player's own guild ({@code myGuild}, case-insensitive). */
    public static Kind kind(String name, String tag, Collection<String> party, String myGuild) {
        if (inParty(name, party)) return Kind.PARTY;
        if (tag != null && myGuild != null && !myGuild.isEmpty() && tag.equalsIgnoreCase(myGuild)) return Kind.GUILD;
        return Kind.NONE;
    }

    /** Whether a name colour is the lawful grey (DR may use an RGB a little off the legacy grey). */
    public static boolean lawful(int rgb) {
        return rgb >= 0 && PlateRules.nearestLegacy(rgb) == '7';
    }

    /** The colour the name is drawn in: the member's (lawful only), else -1 for "keep DR's". */
    public static int recolour(Kind kind, int drRgb) {
        if (kind == Kind.NONE || !lawful(drRgb)) return -1;
        return kind == Kind.PARTY ? PARTY_RGB : GUILD_RGB;
    }

    /** The legacy colour code of a recolour, for the cards' {@code §} strings. */
    public static String code(Kind kind) {
        return kind == Kind.PARTY ? "§d" : "§b";
    }

    /** {@code text} with the chars {@code [start, end)} of its first line drawn in {@code rgb}; the rest keeps its styles. */
    public static Component restyled(Component text, int start, int end, int rgb) {
        MutableComponent out = Component.empty();
        int[] at = {0};
        text.visit(
                (Style style, String s) -> {
                    int from = at[0], to = from + s.length();
                    at[0] = to;
                    if (to <= start || from >= end) {
                        out.append(Component.literal(s).setStyle(style));
                        return java.util.Optional.empty();
                    }
                    int a = Math.max(start, from) - from, b = Math.min(end, to) - from;
                    if (a > 0) out.append(Component.literal(s.substring(0, a)).setStyle(style));
                    out.append(Component.literal(s.substring(a, b)).setStyle(style.withColor(rgb)));
                    if (b < s.length())
                        out.append(Component.literal(s.substring(b)).setStyle(style));
                    return java.util.Optional.empty();
                },
                Style.EMPTY);
        return out;
    }

    /** Whether the names get their party / guild colours. */
    public static boolean coloursOn() {
        return HudSettings.PARTY_NAME_COLOURS.get();
    }

    /** Whether party and guild members are reduced to their name while the player is in PvP combat. */
    public static boolean lightInPvp() {
        return HudSettings.LIGHT_PVP_NAMES.get() && StatusHud.pvpActive(System.currentTimeMillis());
    }

    /** The names in DR's party frame (empty when the player is in no party). */
    public static List<String> party() {
        DrPanels.Panel pn = DrBarsState.panel();
        List<String> out = new ArrayList<>();
        if (pn != null && pn.party) for (DrPanels.Member m : pn.members) out.add(m.name);
        return out;
    }

    /** The player's own guild tag (tab header), or null. */
    public static String guild() {
        return PlayerState.guild();
    }

    /** Who a plate's player is to the viewer, from the live party and guild. */
    /**
     * Allies within {@code radius} blocks of {@code me}: other players whose DR plate (a text display riding on them) names a
     * party or guild member; {@code [0]} how many, {@code [1]} how many of them are below 50 % HP by their plate's health cells.
     */
    public static int[] alliesNear(Player me, double radius) {
        int near = 0, low = 0;
        double r2 = radius * radius;
        for (Player o : me.level().players()) {
            if (o == me || o.distanceToSqr(me) > r2) continue;
            if (kindOf(o) == Kind.NONE) continue;
            near++;
            DrHudText.Plate pl = MobHealthHud.plate(o);
            if (pl != null && pl.cells > 0 && pl.filled / (float) pl.cells < 0.5F) low++;
        }
        return new int[] {near, low};
    }

    /** Hostile mobs within {@code radius} blocks of {@code me}: living non-player entities that carry a DR plate with a health line. */
    public static int enemiesNear(Player me, double radius) {
        int n = 0;
        double r2 = radius * radius;
        for (Entity e : me.level().getEntities(me, me.getBoundingBox().inflate(radius))) {
            if (!(e instanceof net.minecraft.world.entity.LivingEntity le) || e instanceof Player || !le.isAlive())
                continue;
            if (e.distanceToSqr(me) > r2 || MobHealthHud.plate(e) == null) continue;
            n++;
        }
        return n;
    }

    /** Who a player entity is, from DR's plate riding on it; NONE without a player plate. */
    static Kind kindOf(Entity e) {
        for (Entity p : e.getPassengers()) {
            if (!(p instanceof Display.TextDisplay td)) continue;
            Identity id = identity(Displays.text(td));
            if (id != null) return kindOf(id);
        }
        return Kind.NONE;
    }

    public static Kind kindOf(Identity id) {
        return id == null ? Kind.NONE : kind(id.name(), id.tag(), party(), guild());
    }

    private PartyNames() {}
}
