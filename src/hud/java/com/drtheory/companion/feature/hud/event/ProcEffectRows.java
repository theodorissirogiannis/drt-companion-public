package com.drtheory.companion.feature.hud.event;

import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.ProcPlace;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.sound.CustomSounds;
import com.drtheory.companion.platform.sound.ProcSounds;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The proc effects on the Event tab (modular C6a2): a sound switch and a Play button, a sound file and the place of DR's line for
 * each proc kind, over the same keys as before ({@code effects.sound*}, {@code effects.soundFile*}, {@code effects.line*}).
 */
final class ProcEffectRows {

    /** The kinds that have a sound. */
    static final List<ProcKind> SOUND_KINDS =
            List.of(ProcKind.ITEM_FIND, ProcKind.GEM_FIND, ProcKind.KEY_FIND, ProcKind.LOOT_BUFF);

    private ProcEffectRows() {}

    static List<SettingsEntry> entries() {
        List<SettingsEntry> out = new ArrayList<>();
        out.add(new SettingsEntry.Header("procSounds"));
        for (ProcKind k : SOUND_KINDS) {
            out.add(new SettingsEntry.Toggle("sound." + k.id(), Settings.procSound(k)));
            out.add(new SettingsEntry.Custom(
                    "play." + k.id(),
                    cell(
                            () -> Lang.get("drtcompanion.menu.play"),
                            (up, shift) -> ProcSounds.play(k),
                            () -> Lang.get("drtcompanion.settings.event.play", k.label()),
                            () -> null)));
        }
        out.add(new SettingsEntry.Header("procFiles"));
        for (ProcKind k : SOUND_KINDS) {
            Setting<String> s = Settings.procSoundFile(k);
            out.add(new SettingsEntry.Custom(
                    "file." + k.id(),
                    cell(
                            () -> {
                                String f = s.stored();
                                return f == null || f.isEmpty() ? Lang.get("drtcompanion.menu.builtIn") : f;
                            },
                            (up, shift) -> stepFile(s, up),
                            () -> Lang.get("drtcompanion.settings.event.soundFile", k.label()),
                            () -> Lang.get("drtcompanion.settings.event.soundFileDesc", CustomSounds.FOLDER))));
        }
        out.add(new SettingsEntry.Header("procLines"));
        for (ProcKind k : ProcKind.values()) {
            if (!k.inSettings()) continue;
            Setting<String> s = Settings.procLine(k);
            out.add(new SettingsEntry.Custom(
                    "line." + k.id(),
                    cell(
                            () -> ProcPlace.parse(s.stored()).label(),
                            (up, shift) -> stepLine(s, up),
                            () -> Lang.get("drtcompanion.settings.event.line", k.label()),
                            () -> k == ProcKind.OTHER
                                    ? Lang.get("drtcompanion.settings.event.lineDescOther")
                                    : Lang.get("drtcompanion.settings.event.lineDesc", k.label()))));
        }
        return out;
    }

    /** A click on a "sound file" row: the next file (right half) or the previous one; the bundled sound comes between the ends. */
    static void stepFile(Setting<String> s, boolean up) {
        CompanionConfig.update(s, CustomSounds.step(CustomSounds.list(ProcSounds.folder()), s.stored(), !up));
    }

    /** A click on a "DR's proc line" row: the next place (right half) or the previous one. */
    static void stepLine(Setting<String> s, boolean up) {
        ProcPlace p = ProcPlace.parse(s.stored());
        CompanionConfig.update(s, (up ? p.next() : p.previous()).id());
    }

    private static SettingsEntry.Custom.Cell cell(
            java.util.function.Supplier<String> value,
            java.util.function.BiConsumer<Boolean, Boolean> click,
            java.util.function.Supplier<String> label,
            java.util.function.Supplier<@Nullable String> desc) {
        return new SettingsEntry.Custom.Cell() {
            @Override
            public String value() {
                return value.get();
            }

            @Override
            public @Nullable String label() {
                return label.get();
            }

            @Override
            public @Nullable String desc() {
                return desc.get();
            }

            @Override
            public void click(boolean up, boolean shift) {
                click.accept(up, shift);
            }
        };
    }
}
