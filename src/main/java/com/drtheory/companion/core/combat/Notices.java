package com.drtheory.companion.core.combat;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** DR's centred combat notices and the sounds that go with the procs. Pure. */
public final class Notices {

    /** A notice: the proc and, for the opponent's defence, the name in brackets (else null). */
    public record Notice(Proc proc, @Nullable String name) {}

    private static final Pattern OPP = Pattern.compile("^OPPONENT (DODGED|BLOCKED|REFLECTED|GUARDED) \\((.+)\\)$");

    /** "GUARDED 120 DMG (50 GUARD)": your guard took a hit. */
    private static final Pattern GUARDED = Pattern.compile("^GUARDED [\\d,]+ DMG \\([\\d,]+ GUARD\\)$");
    /** "GUARD +50": guard gained. */
    private static final Pattern GUARD_GAIN = Pattern.compile("^GUARD \\+[\\d,]+$");

    /** The accuracy sound: a hit that went through a dodge or block (see {@link CombatTracker}). */
    public static final String ACCURACY_SOUND = "entity.splash_potion.break";

    private Notices() {}

    /** The proc a notice's inner text ("TARGET EXECUTED", "CRIT", "OPPONENT DODGED (X)") stands for, or null for any other notice. */
    public static @Nullable Notice parse(String text) {
        String t = text.trim();
        if (t.equals("CRIT")) return new Notice(Proc.OUT_CRIT, null);
        Matcher m = OPP.matcher(t);
        if (m.matches()) {
            Proc p = switch (m.group(1)) {
                case "DODGED" -> Proc.OPP_DODGE;
                case "BLOCKED" -> Proc.OPP_BLOCK;
                case "GUARDED" -> Proc.OPP_GUARD;
                default -> Proc.OPP_REFLECT;
            };
            return new Notice(p, m.group(2).trim());
        }
        if (GUARDED.matcher(t).matches()) return new Notice(Proc.MY_GUARD, null);
        if (GUARD_GAIN.matcher(t).matches()) return new Notice(Proc.MY_GUARD_GAIN, null);
        boolean target = t.startsWith("TARGET ");
        String word = target ? t.substring(7).trim() : t;
        Proc p;
        if (target) p = out(word);
        else if (word.equals("DODGED") || word.equals("BLOCKED") || word.equals("REFLECTED")) p = mine(word);
        else p = in(word);
        return p == null ? null : new Notice(p, null);
    }

    private static @Nullable Proc out(String w) {
        return switch (w) {
            case "EXECUTED" -> Proc.OUT_EXECUTE;
            case "SHATTERED" -> Proc.OUT_SHATTER;
            case "CLEAVED" -> Proc.OUT_CLEAVE;
            case "SCORCHED" -> Proc.OUT_SCORCH;
            case "PURIFIED" -> Proc.OUT_PURIFY;
            case "SHOCKED" -> Proc.OUT_SHOCK;
            case "VOIDED" -> Proc.OUT_VOID;
            case "POISONED" -> Proc.OUT_POISON;
            case "GLOWING" -> Proc.OUT_GLOW;
            case "CRUSHED" -> Proc.OUT_CRUSH;
            case "CHILLED" -> Proc.OUT_CHILL;
            case "SLOWED" -> Proc.OUT_SLOW;
            case "SILENCED" -> Proc.OUT_SILENCE;
            default -> null;
        };
    }

    private static @Nullable Proc in(String w) {
        return switch (w) {
            case "EXECUTED" -> Proc.IN_EXECUTE;
            case "SHATTERED" -> Proc.IN_SHATTER;
            case "CLEAVED" -> Proc.IN_CLEAVE;
            case "CRUSHED" -> Proc.IN_CRUSH;
            case "SCORCHED" -> Proc.IN_SCORCH;
            case "PURIFIED" -> Proc.IN_PURIFY;
            case "CHILLED" -> Proc.IN_CHILL;
            case "SHOCKED" -> Proc.IN_SHOCK;
            case "VOIDED" -> Proc.IN_VOID;
            case "POISONED" -> Proc.IN_POISON;
            case "SLOWED" -> Proc.IN_SLOW;
            case "GLOWING" -> Proc.IN_GLOW;
            case "SILENCED" -> Proc.IN_SILENCE;
            default -> null;
        };
    }

    private static Proc mine(String w) {
        return switch (w) {
            case "DODGED" -> Proc.MY_DODGE;
            case "BLOCKED" -> Proc.MY_BLOCK;
            default -> Proc.MY_REFLECT;
        };
    }

    /**
     * The proc a sound stands for, or null: crit {@code entity.player.attack.crit}, execute {@code entity.player.hurt} at pitch 0.5, opponent
     * dodged {@code entity.zombie.infect}, opponent blocked {@code entity.zombie.attack_iron_door}, cleave {@code entity.player.attack.sweep},
     * shatter {@code item.shield.break}, scorch {@code entity.blaze.shoot}, poison {@code entity.puffer_fish.sting}, shock
     * {@code entity.breeze.deflect}, purify {@code block.enchantment_table.use}. The accuracy sound is {@link #ACCURACY_SOUND}, handled apart.
     */
    public static @Nullable Proc ofSound(String id, float pitch) {
        String s = id.toLowerCase(Locale.ROOT);
        if (s.startsWith("minecraft:")) s = s.substring(10);
        return switch (s) {
            case "entity.player.attack.crit" -> Proc.OUT_CRIT;
            case "entity.player.hurt" -> Math.abs(pitch - 0.5F) < 0.05F ? Proc.OUT_EXECUTE : null;
            case "entity.zombie.infect" -> Proc.OPP_DODGE;
            case "entity.zombie.attack_iron_door" -> Proc.OPP_BLOCK;
            case "entity.player.attack.sweep" -> Proc.OUT_CLEAVE;
            case "item.shield.break" -> Proc.OUT_SHATTER;
            case "entity.blaze.shoot" -> Proc.OUT_SCORCH;
            case "entity.puffer_fish.sting" -> Proc.OUT_POISON;
            case "entity.breeze.deflect" -> Proc.OUT_SHOCK;
            case "block.enchantment_table.use" -> Proc.OUT_PURIFY;
            default -> null;
        };
    }

    /** Whether a sound id is the accuracy sound. */
    public static boolean isAccuracySound(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        return s.equals(ACCURACY_SOUND) || s.equals("minecraft:" + ACCURACY_SOUND);
    }
}
